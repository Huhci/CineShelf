"""Append classes.dex to an APK produced by aapt2 link (no zip utility required)."""
import sys
import zipfile


def main():
    if len(sys.argv) != 3:
        print("usage: add_dex.py <apk> <classes.dex>", file=sys.stderr)
        return 2
    apk, dex = sys.argv[1], sys.argv[2]
    with zipfile.ZipFile(apk, "r") as zf:
        names = set(zf.namelist())
    if "classes.dex" in names:
        print("classes.dex already present in", apk, file=sys.stderr)
        return 1
    with zipfile.ZipFile(apk, "a", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.write(dex, "classes.dex")
    print("added classes.dex ->", apk)
    return 0


if __name__ == "__main__":
    sys.exit(main())
