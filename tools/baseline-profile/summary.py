"""Prints a Markdown table comparing two macrobenchmark result files (before and after a new profile)."""
import json
import sys

ROWS = [
    ("startupWithoutProfile", "metrics", "timeToInitialDisplayMs", "median", "Cold start, no profile (ms)"),
    ("startupWithProfile", "metrics", "timeToInitialDisplayMs", "median", "Cold start, with profile (ms)"),
    ("scrollWithoutProfile", "sampledMetrics", "frameDurationCpuMs", "P90", "Scroll frame time P90, no profile (ms)"),
    ("scrollWithProfile", "sampledMetrics", "frameDurationCpuMs", "P90", "Scroll frame time P90, with profile (ms)"),
    ("scrollWithoutProfile", "sampledMetrics", "frameOverrunMs", "P90", "Scroll frame overrun P90, no profile (ms)"),
    ("scrollWithProfile", "sampledMetrics", "frameOverrunMs", "P90", "Scroll frame overrun P90, with profile (ms)"),
]


def load(path):
    try:
        with open(path) as f:
            return {b["name"]: b for b in json.load(f).get("benchmarks", [])}
    except (OSError, ValueError):
        return {}


def value(results, test, group, metric, stat):
    try:
        return "%.1f" % results[test][group][metric][stat]
    except (KeyError, TypeError):
        return "–"


before, after = load(sys.argv[1]), load(sys.argv[2])
print("### Speed on the CI emulator (lower is better)\n")
print("| Measurement | Committed profile | New profile |")
print("|---|---:|---:|")
for test, group, metric, stat, label in ROWS:
    print(f"| {label} | {value(before, test, group, metric, stat)} | {value(after, test, group, metric, stat)} |")
print("\nEmulator timings are only good for comparing these columns with each other, not for real-phone numbers.")
