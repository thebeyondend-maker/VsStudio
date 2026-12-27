"""Build step: packs Clang for arm64 (from Termux) into the APK. A failure does not stop the build."""
import hashlib, pathlib, subprocess, tempfile, urllib.request

REPO = "https://packages.termux.dev/apt/termux-main/"
OUT = pathlib.Path(__file__).parent / "app/src/main/assets/toolchain.tgz"

def get(path):
    with urllib.request.urlopen(REPO + path, timeout=120) as r:
        return r.read()

def resolve(index, wanted):
    pkgs = {}
    for block in index.split("\n\n"):
        f = dict(l.split(": ", 1) for l in block.splitlines() if ": " in l and l[0] != " ")
        if "Package" in f:
            pkgs[f["Package"]] = f
    todo, found = list(wanted), {}
    while todo:
        name = todo.pop()
        if name in pkgs and name not in found:
            found[name] = pkgs[name]
            deps = pkgs[name].get("Depends", "").split(",")
            todo += [d.split("|")[0].split("(")[0].strip() for d in deps if d.strip()]
    missing = set(wanted) - set(found)
    if missing:
        raise RuntimeError(f"Packages not found: {missing}")
    return found

def main():
    if OUT.exists():
        return
    index = get("dists/stable/main/binary-aarch64/Packages").decode()
    with tempfile.TemporaryDirectory() as tmp:
        root, deb = pathlib.Path(tmp) / "root", pathlib.Path(tmp) / "p.deb"
        for name, info in resolve(index, ["clang", "lld"]).items():
            data = get(info["Filename"])
            if hashlib.sha256(data).hexdigest() != info["SHA256"]:
                raise RuntimeError(f"Bad checksum: {name}")
            deb.write_bytes(data)
            subprocess.run(["dpkg-deb", "-x", deb, root], check=True)
        OUT.parent.mkdir(parents=True, exist_ok=True)
        part = OUT.with_suffix(".part")
        subprocess.run(["tar", "-czf", part, "--exclude=./share",
                        "-C", root / "data/data/com.termux/files/usr", "."], check=True)
        part.rename(OUT)
        print(f"toolchain: {OUT.stat().st_size // 1_000_000} MB")

if __name__ == "__main__":
    main()
