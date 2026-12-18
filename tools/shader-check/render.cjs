// Test-renders the exported shaders with WebGL 1 (GLSL ES 1.00, like OpenGL ES 2.0 on Android) in headless
// Chromium and checks them. Usage: node render.cjs <shader-check dir>
const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');

const dir = process.argv[2];
const read = (f) => fs.readFileSync(path.join(dir, f));
const text = (f) => read(f).toString();
const cases = JSON.parse(text('cases.json'));
const samples = {};
for (const [name, [w, h]] of Object.entries(cases.samples)) samples[name] = { w, h, data: read(`${name}.rgba`).toString('base64') };
const refs = {};
for (const c of cases.cases) refs[c.name] = read(`ref_${c.name}.rgba`).toString('base64');
const shaders = {};
for (const f of ['editor', 'grade_effect', 'enhance_effect']) shaders[f] = { vert: text(`${f}.vert`), frag: text(`${f}.frag`) };

(async () => {
  const browser = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const page = await browser.newPage();
  const result = await page.evaluate(({ samples, refs, cases, shaders }) => {
    const decode = (b64) => Uint8Array.from(atob(b64), (c) => c.charCodeAt(0));
    for (const s of Object.values(samples)) s.px = decode(s.data);
    const canvas = document.createElement('canvas');
    const gl = canvas.getContext('webgl', { preserveDrawingBuffer: true, premultipliedAlpha: false });
    if (!gl) return { fatal: 'no WebGL' };
    const highp = gl.getShaderPrecisionFormat(gl.FRAGMENT_SHADER, gl.HIGH_FLOAT).precision > 0;

    const programs = {};
    for (const [name, s] of Object.entries(shaders)) {
      const compile = (type, src) => {
        const sh = gl.createShader(type); gl.shaderSource(sh, src); gl.compileShader(sh);
        if (!gl.getShaderParameter(sh, gl.COMPILE_STATUS)) throw new Error(`${name}: ${gl.getShaderInfoLog(sh)}`);
        return sh;
      };
      const p = gl.createProgram();
      gl.attachShader(p, compile(gl.VERTEX_SHADER, s.vert)); gl.attachShader(p, compile(gl.FRAGMENT_SHADER, s.frag));
      gl.linkProgram(p);
      if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(`${name}: link ${gl.getProgramInfoLog(p)}`);
      programs[name] = p;
    }
    const quad = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, quad);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);

    // Renders sample `img` ({w,h,px}) with a program into outW x outH; returns RGBA bytes (row 0 = top).
    function render(programName, img, outW, outH, uniforms) {
      const p = programs[programName];
      canvas.width = outW; canvas.height = outH;
      gl.viewport(0, 0, outW, outH);
      gl.useProgram(p);
      const tex = gl.createTexture();
      gl.activeTexture(gl.TEXTURE0);
      gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.pixelStorei(gl.UNPACK_ALIGNMENT, 1);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, img.w, img.h, 0, gl.RGBA, gl.UNSIGNED_BYTE, img.px);
      for (const [k, v] of [[gl.TEXTURE_MIN_FILTER, gl.LINEAR], [gl.TEXTURE_MAG_FILTER, gl.LINEAR], [gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE]]) gl.texParameteri(gl.TEXTURE_2D, k, v);
      const attr = programName === 'editor' ? 'aPosition' : 'aFramePosition';
      const loc = gl.getAttribLocation(p, attr);
      gl.bindBuffer(gl.ARRAY_BUFFER, quad);
      gl.enableVertexAttribArray(loc);
      gl.vertexAttribPointer(loc, 2, gl.FLOAT, false, 0, 0);
      if (attr === 'aFramePosition') gl.vertexAttrib4f(loc, 0, 0, 0, 1);
      const sampler = programName === 'editor' ? 'uTex' : 'uTexSampler';
      gl.uniform1i(gl.getUniformLocation(p, sampler), 0);
      for (const [name, v] of Object.entries(uniforms)) {
        const u = gl.getUniformLocation(p, name);
        if (u === null) continue; // optimised away or not in this program
        if (typeof v === 'number') gl.uniform1f(u, v); else if (v.length === 2) gl.uniform2fv(u, v); else gl.uniform4fv(u, v);
      }
      gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
      const out = new Uint8Array(outW * outH * 4);
      gl.readPixels(0, 0, outW, outH, gl.RGBA, gl.UNSIGNED_BYTE, out);
      gl.deleteTexture(tex);
      return { w: outW, h: outH, px: out };
    }
    const gradeUniforms = (values) => Object.fromEntries(cases.uniformNames.map((n, i) => [n, values[i]]));
    const zeroGrade = gradeUniforms(new Array(10).fill(0));
    const enhanceUniforms = (sharpen, denoise, deband, texel) => ({ uSharpen: sharpen, uDenoise: denoise, uDeband: deband, uTexel: texel });
    const full = [0, 0, 1, 1];
    const diff = (a, b) => {
      let max = 0, sum = 0, n = 0;
      for (let i = 0; i < a.px.length; i++) { if (i % 4 === 3) continue; const d = Math.abs(a.px[i] - b.px[i]); max = Math.max(max, d); sum += d; n++; }
      return { max, mean: sum / n };
    };
    const lum = (img, x, y) => { const i = (y * img.w + x) * 4; return 0.2126 * img.px[i] + 0.7152 * img.px[i + 1] + 0.0722 * img.px[i + 2]; };
    const checks = [];
    const check = (name, ok, detail) => checks.push({ name, ok, detail });
    const shots = {};

    // 1. Grade: GPU (editor pipeline and Media3 effect) against the CPU mirror.
    const crop = cases.crop; // left, top, right, bottom
    const posRect = [crop[0], crop[1], crop[2] - crop[0], crop[3] - crop[1]];
    const scene = samples.scene;
    for (const c of cases.cases) {
      const ref = { w: scene.w, h: scene.h, px: decode(refs[c.name]) };
      const gpu = render('editor', scene, scene.w, scene.h, { ...gradeUniforms(c.uniforms), ...enhanceUniforms(0, 0, 0, [1 / scene.w, 1 / scene.h]), uSrc: full, uPos: posRect });
      const d = diff(gpu, ref);
      check(`grade ${c.name}: editor shader = CPU mirror`, d.max <= 2 && d.mean < 0.6, `max ${d.max}, mean ${d.mean.toFixed(3)}`);
      shots[`grade_${c.name}`] = gpu;
    }
    // The Media3 effect grades the cropped frame (vignette centred on it): compare against the CPU reference
    // with the vignette on the whole frame by using uPos = full for the editor shader.
    for (const c of cases.cases) {
      const viaEditor = render('editor', scene, scene.w, scene.h, { ...gradeUniforms(c.uniforms), ...enhanceUniforms(0, 0, 0, [1 / scene.w, 1 / scene.h]), uSrc: full, uPos: full });
      const viaEffect = render('grade_effect', scene, scene.w, scene.h, gradeUniforms(c.uniforms));
      const d = diff(viaEditor, viaEffect);
      check(`grade ${c.name}: Media3 effect = editor shader`, d.max <= 2, `max ${d.max}`);
    }
    // Export mode: drawing only the crop (uSrc = uPos = crop) equals cropping the preview-mode render.
    {
      const c = cases.cases.find((x) => x.name === 'everything');
      const big = render('editor', scene, scene.w, scene.h, { ...gradeUniforms(c.uniforms), ...enhanceUniforms(0.6, 0.4, 0, [1 / scene.w, 1 / scene.h]), uSrc: full, uPos: posRect });
      const cx = Math.round(crop[0] * scene.w), cy = Math.round(crop[1] * scene.h);
      const cw = Math.round((crop[2] - crop[0]) * scene.w), ch = Math.round((crop[3] - crop[1]) * scene.h);
      const rect = [cx / scene.w, cy / scene.h, cw / scene.w, ch / scene.h];
      const cropped = render('editor', scene, cw, ch, { ...gradeUniforms(c.uniforms), ...enhanceUniforms(0.6, 0.4, 0, [1 / scene.w, 1 / scene.h]), uSrc: rect, uPos: rect });
      let max = 0;
      for (let y = 0; y < ch; y++) for (let x = 0; x < cw; x++) for (let k = 0; k < 3; k++) {
        max = Math.max(max, Math.abs(cropped.px[(y * cw + x) * 4 + k] - big.px[((y + cy) * scene.w + x + cx) * 4 + k]));
      }
      check('export crop = cropped preview (enhance before crop, vignette on crop)', max <= 2, `max ${max}`);
    }

    // 2. Enhance.
    const noisy = samples.noisy, banded = samples.banded;
    const texelOf = (img) => [1 / img.w, 1 / img.h];
    const enh = (img, s, d, b, texel = texelOf(img), program = 'editor') =>
      render(program, img, img.w, img.h, program === 'editor'
        ? { ...zeroGrade, ...enhanceUniforms(s, d, b, texel), uSrc: full, uPos: full }
        : enhanceUniforms(s, d, b, texel));
    {
      const d = diff(enh(scene, 0, 0, 0), { px: scene.px });
      check('enhance off = unchanged picture', d.max <= 1, `max ${d.max}`);
    }
    const flatStd = (img) => { let s = 0, s2 = 0, n = 0; for (let y = 10; y < 180; y++) for (let x = 10; x < 100; x++) { const v = lum(img, x, y); s += v; s2 += v * v; n++; } const m = s / n; return Math.sqrt(s2 / n - m * m); };
    const edge = (img) => { let s = 0; for (let y = 10; y < 180; y++) s += lum(img, 125, y) - lum(img, 112, y); return s / 170; };
    {
      const out = enh(noisy, 0, 1, 0);
      const before = flatStd(noisy), after = flatStd(out);
      check('denoise reduces noise by more than 40%', after < before * 0.6, `std ${before.toFixed(2)} -> ${after.toFixed(2)}`);
      check('denoise keeps the edge', edge(out) > edge(noisy) * 0.9, `edge ${edge(noisy).toFixed(1)} -> ${edge(out).toFixed(1)}`);
      shots.denoise_before = noisy; shots.denoise_after = out;
    }
    {
      // Sharpen: contrast right at the colour patch borders goes up; flat areas barely change.
      const out = enh(scene, 1, 0, 0);
      // Patch border between x = 39 and 40 (skin tone | red): a 3x3 sharpen makes the step across it larger.
      const across = (img) => { let s = 0; for (let y = 35; y < 85; y++) s += Math.abs(lum(img, 40, y) - lum(img, 39, y)); return s / 50; };
      check('sharpen increases edge contrast', across(out) > across(scene) * 1.05, `${across(scene).toFixed(1)} -> ${across(out).toFixed(1)}`);
      shots.sharpen_after = out;
    }
    {
      // Sharpen must be visible in the editor, which shows a photo about 3x smaller than it is saved. Real
      // photos are mostly soft, low-contrast texture (skin, leaves, fabric), not hard edges: build such a
      // texture (detail of +/-6..12 levels at a 6..16 px scale), shrink it 3x like the preview, sharpen with
      // the texel ratio (one step = one saved pixel) and measure how much the texture's contrast rises.
      const W = 240, H = 192, f = 3;
      const big = { w: W, h: H, px: new Uint8Array(W * H * 4) };
      for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
        const t = 0.045 * Math.sin(x * 0.41 + 1.3 * Math.sin(y * 0.23)) * Math.sin(y * 0.37)
          + 0.03 * Math.sin((x + 2 * y) * 0.83) + 0.025 * Math.sin((3 * x - y) * 0.29);
        const base = [0.62, 0.48, 0.40];
        for (let k = 0; k < 3; k++) big.px[(y * W + x) * 4 + k] = Math.round(Math.min(1, Math.max(0, base[k] + t * (1 - 0.2 * k))) * 255);
        big.px[(y * W + x) * 4 + 3] = 255;
      }
      const sw = W / f, sh = H / f, px = new Uint8Array(sw * sh * 4);
      for (let y = 0; y < sh; y++) for (let x = 0; x < sw; x++) for (let k = 0; k < 4; k++) { let s = 0; for (let dy = 0; dy < f; dy++) for (let dx = 0; dx < f; dx++) s += big.px[((f * y + dy) * W + f * x + dx) * 4 + k]; px[(y * sw + x) * 4 + k] = Math.round(s / (f * f)); }
      const small = { w: sw, h: sh, px };
      const std = (img) => { let s = 0, s2 = 0, n = 0; for (let y = 4; y < img.h - 4; y++) for (let x = 4; x < img.w - 4; x++) { const v = lum(img, x, y); s += v; s2 += v * v; n++; } const m = s / n; return Math.sqrt(s2 / n - m * m); };
      const half = enh(small, 0.5, 0, 0, [1 / W, 1 / H]), out = enh(small, 1, 0, 0, [1 / W, 1 / H]);
      const gain = (img) => std(img) / std(small);
      check('sharpen is clearly visible on photo texture in a 1/3-size preview', gain(out) >= 1.35 && gain(half) >= 1.15,
        `texture contrast x${gain(half).toFixed(2)} at 50, x${gain(out).toFixed(2)} at 100`);
      // and the full-size export must not blow out: highest boost on the hard patch edges stays bounded
      const ex = enh(scene, 1, 0, 0), dd = diff(ex, scene);
      check('sharpen 100 on hard edges stays bounded (no heavy halos)', dd.max <= 90, `max change ${dd.max}`);
      shots.sharpen_preview_before = small; shots.sharpen_preview_after = out;
    }
    {
      const out = enh(banded, 0, 0, 1);
      const maxStep = (img) => { let m = 0; for (let y = 20; y < 170; y++) for (let x = 1; x < img.w; x++) { const i = (y * img.w + x) * 4; m = Math.max(m, Math.abs(img.px[i + 2] - img.px[i - 2])); } return m; };
      // Distance from the smooth gradient the steps were cut from (blue channel: 0.3 + 0.3 t, shifted by the half step the quantising floor() removed). Dithering adds a
      // little noise on purpose, so this, not the pixel-to-pixel step, is the measure.
      const fromSmooth = (img) => { let s = 0, n = 0; for (let y = 20; y < 170; y++) for (let x = 20; x < img.w - 20; x++) { const i = (y * img.w + x) * 4; s += Math.abs(img.px[i + 2] - (0.3 + 0.3 * (x / (img.w - 1) - 0.5 / 14)) * 255); n++; } return s / n; };
      check('fix banding softens the steps', maxStep(out) < maxStep(banded) && fromSmooth(out) < fromSmooth(banded) * 0.8, `max step ${maxStep(banded)} -> ${maxStep(out)}, distance from smooth gradient ${fromSmooth(banded).toFixed(2)} -> ${fromSmooth(out).toFixed(2)}`);
      shots.deband_before = banded; shots.deband_after = out;
    }
    {
      // Media3 Enhance effect = editor shader (same GLSL).
      const a = enh(scene, 0.7, 0.5, 1), b = enh(scene, 0.7, 0.5, 1, texelOf(scene), 'enhance_effect');
      const d = diff(a, b);
      check('Media3 enhance effect = editor shader', d.max <= 1, `max ${d.max}`);
    }

    // 3. Texel ratio: a half-size preview with the scaled step looks closer to the (downscaled) export than
    //    one with a step of one preview pixel.
    {
      const src = noisy;
      const half = { w: src.w / 2, h: src.h / 2 };
      const shrink = (img) => { const px = new Uint8Array(half.w * half.h * 4); for (let y = 0; y < half.h; y++) for (let x = 0; x < half.w; x++) for (let k = 0; k < 4; k++) { let s = 0; for (const [dx, dy] of [[0, 0], [1, 0], [0, 1], [1, 1]]) s += img.px[((2 * y + dy) * img.w + 2 * x + dx) * 4 + k]; px[(y * half.w + x) * 4 + k] = Math.round(s / 4); } return { w: half.w, h: half.h, px }; };
      const exportThenShrink = shrink(enh(src, 1, 0.6, 0));
      const small = shrink(src);
      const scaled = enh(small, 1, 0.6, 0, [1 / src.w, 1 / src.h]);  // texelFor(preview, export) = 1/export
      const naive = enh(small, 1, 0.6, 0, [1 / small.w, 1 / small.h]);
      const ds = diff(scaled, exportThenShrink), dn = diff(naive, exportThenShrink);
      check('texel ratio: preview closer to the saved result', ds.mean < dn.mean, `mean diff scaled ${ds.mean.toFixed(2)} vs unscaled ${dn.mean.toFixed(2)}`);
    }

    // Contact sheet for a visual look.
    const order = ['grade_identity', 'grade_exposure_up', 'grade_contrast_brightness', 'grade_bw', 'grade_warm_tint', 'grade_vignette_fade', 'grade_everything', 'sharpen_after', 'sharpen_preview_before', 'sharpen_preview_after', 'denoise_before', 'denoise_after', 'deband_before', 'deband_after'];
    const cell = 320, rows = Math.ceil(order.length / 4);
    const sheet = document.createElement('canvas'); sheet.width = cell * 4; sheet.height = 250 * rows;
    const ctx = sheet.getContext('2d'); ctx.fillStyle = '#111'; ctx.fillRect(0, 0, sheet.width, sheet.height);
    order.forEach((k, i) => {
      const img = shots[k]; const id = new ImageData(new Uint8ClampedArray(img.px.length), img.w, img.h);
      for (let j = 0; j < img.px.length; j++) id.data[j] = j % 4 === 3 ? 255 : img.px[j];
      const c = document.createElement('canvas'); c.width = img.w; c.height = img.h; c.getContext('2d').putImageData(id, 0, 0);
      ctx.drawImage(c, (i % 4) * cell, Math.floor(i / 4) * 250);
      ctx.fillStyle = '#fff'; ctx.font = '13px sans-serif'; ctx.fillText(k, (i % 4) * cell + 4, Math.floor(i / 4) * 250 + 246);
    });
    return { highp, checks, sheet: sheet.toDataURL('image/png') };
  }, { samples, refs, cases, shaders });
  await browser.close();
  if (result.fatal) { console.error(result.fatal); process.exit(1); }
  console.log(`WebGL fragment highp: ${result.highp}`);
  let failed = 0;
  for (const c of result.checks) { console.log(`${c.ok ? 'ok  ' : 'FAIL'}  ${c.name}  (${c.detail})`); if (!c.ok) failed++; }
  fs.writeFileSync(path.join(dir, 'contact-sheet.png'), Buffer.from(result.sheet.split(',')[1], 'base64'));
  console.log(`contact sheet: ${path.join(dir, 'contact-sheet.png')}`);
  if (failed) { console.error(`${failed} check(s) failed`); process.exit(1); }
  console.log('all shader checks passed');
})().catch((e) => { console.error(e); process.exit(1); });
