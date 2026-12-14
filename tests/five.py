"""Regression for the 9884-frame five-round recording with the user on the left."""
import re
from pathlib import Path
import subprocess
import sys

def check(lines):
    assert any("9884 frames" in line for line in lines), "Expected the five-round recording"
    windows = {
        "Round start reset": [15,93,137,182,259],
        "L .*开始计时": [22.6,38.2,56.8,74.9,112.7,163.2,208.3,233.8,277.7,294.2],
        "R .*开始计时": [40.1,55.4,73,116.1,146.2,161.4,195.8,213.8,229.3,295.4],
        "R 4→0 已过滤": [233.9,306.2],
    }
    for pattern, expected in windows.items():
        actual = [float(line.split("s")[0]) for line in lines if re.search(pattern, line)]
        assert len(actual)==len(expected), (pattern,actual)
        assert all(abs(a-e)<(5 if pattern.startswith("Round") else 1.5)
                   for a,e in zip(actual,expected)), (pattern,actual)
    assert not any(re.search(r"enemy\s+0\b", line) for line in lines)
    assert all(re.search(r"enemy\s+1\b", line) for line in lines if "开始计时" in line)
    print("PASS: 5 round resets, 10+10 timers, 2 filtered right-side ultimates, correct side at triggers")

if __name__ == "__main__":
    script = Path(__file__).with_name("video.py")
    result = subprocess.run([sys.executable, str(script), sys.argv[1], sys.argv[2], "80"],
                            check=True,stdout=subprocess.PIPE)
    check(result.stdout.decode("utf-8").splitlines())
