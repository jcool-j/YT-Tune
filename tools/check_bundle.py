"""Check the upstream bundle or restore it from the pinned checkout."""
import argparse
import subprocess
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("checkout", type=Path)
parser.add_argument("--sync", action="store_true")
args = parser.parse_args()
revision = "1ac180b16c65041f45248ac5b0a1301eed83b514"
blob = "cdf6d85d8a0879f9c38259ce9afc181a1f12b60f"
source = Path("extension/main.js")
target = Path(__file__).resolve().parents[1] / "app/src/main/assets/youtube-premium.js"


def git(*cmd):
    return subprocess.check_output(["git", "-C", args.checkout, *cmd])


if git("rev-parse", "HEAD").decode().strip() != revision:
    raise SystemExit("Check out " + revision)
if git("rev-parse", "HEAD:extension/main.js").decode().strip() != blob:
    raise SystemExit("Unexpected upstream blob")
data = git("cat-file", "blob", blob)
if (args.checkout / source).read_bytes().replace(b"\r\n", b"\n") != data:
    raise SystemExit("Generated bundle differs from pinned source")
if args.sync:
    target.write_bytes(data)
if target.read_bytes().replace(b"\r\n", b"\n") != data:
    raise SystemExit("Local bundle differs. Inspect before using --sync.")
print("Verified", blob)
