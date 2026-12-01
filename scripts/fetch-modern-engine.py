#!/usr/bin/env python3
"""Stage pinned Wayondroid engine libraries (GPL-3.0); original source in third_party/wayondroid/NOTICE.md."""
import hashlib, pathlib, sys, zipfile
apk=pathlib.Path(sys.argv[1])
assert hashlib.sha256(apk.read_bytes()).hexdigest()=="785ad82a1b135e7b85419c17b5098337a1f339847d8a837749d03474bda7207e"
out=pathlib.Path("app/src/main/jniLibs/arm64-v8a")
out.mkdir(parents=True,exist_ok=True)
required={"libvine_helper.so","libvine_runtime.so","libtawcroot.so","libbinderd.so","libvine_wl.so","libvine_pulse.so","libvine_gralloc.so","libvine_hal_service.so","libvine_lmkd.so","libvine_mediascan.so","libvine_vold_shim.so","libvine_kumquat.so","libvine_vk_gfxstream.so","libgfxstream_backend.so","libc++_shared.so"}
with zipfile.ZipFile(apk) as z:
    names={pathlib.PurePosixPath(n).name:n for n in z.namelist() if n.startswith("lib/arm64-v8a/") and n.endswith(".so")}
    missing=required-names.keys()
    if missing: raise SystemExit("Missing Wayondroid engine binaries: "+", ".join(sorted(missing)))
    for name in sorted(names):
        if name.startswith("libvine_") or name in required:
            (out/name).write_bytes(z.read(names[name]))
            print(name, (out/name).stat().st_size)
