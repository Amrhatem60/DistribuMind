"""Count UTF-8 source files and physical lines in the current academic worktree."""

from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[2]
GROUPS = {
    "Backend Java main": ("Backend/src/main/java/", ".java"),
    "Backend Java tests": ("Backend/src/test/java/", ".java"),
    "Frontend JavaScript": ("Frontend/src/", ".js"),
    "Frontend JSX": ("Frontend/src/", ".jsx"),
    "Frontend CSS": ("Frontend/src/", ".css"),
    "AI Python": ("AI-Service/", ".py"),
    "Verification Python": ("verification/", ".py"),
    "Flyway SQL": ("Backend/src/main/resources/db/migration/", ".sql"),
}
def files():
    raw = subprocess.check_output(["git", "ls-files", "--cached", "--others", "--exclude-standard", "-z"], cwd=ROOT)
    return sorted(set(raw.decode("utf-8").split("\0")) - {""})


def main():
    candidates = files()
    groups = {name: [path for path in candidates if path.startswith(prefix) and path.endswith(suffix)]
              for name, (prefix, suffix) in GROUPS.items()}
    groups["Project Markdown"] = [path for path in candidates if path.lower().endswith(".md")
                                  and not path.startswith((".", "artifacts/"))]
    print("| Area | Files | Lines |\n|---|---:|---:|")
    for section, paths in groups.items():
        existing = [ROOT / path for path in paths if (ROOT / path).is_file()]
        print(f"| {section} | {len(existing):,} | {sum(len(p.read_text(encoding='utf-8-sig').splitlines()) for p in existing):,} |")


if __name__ == "__main__":
    main()
