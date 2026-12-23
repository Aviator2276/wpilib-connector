"""Partition the pinned Lite GLB without changing its mesh coordinates or materials."""

import json
import struct
from pathlib import Path


def split(folder: Path):
    data = (folder / "model.glb").read_bytes()
    size = struct.unpack_from("<I", data, 12)[0]
    doc = json.loads(data[20 : 20 + size])
    binary = memoryview(data)[28 + size :]
    cfg = json.loads((folder / "config.json").read_text())
    # Six wheel pairs then the launcher, indexing flaps and two intake shafts.
    # Order matches Viewer.components(). Parents in this export are identity groups.
    if cfg["components"] or any(
        n.keys() & {"matrix", "rotation", "translation", "scale"}
        for n in doc["nodes"]
        if "children" in n
    ):
        raise ValueError("Review KitBot hierarchy and component transforms")
    groups = [[] for _ in range(10)]
    for i, n in enumerate(doc["nodes"]):
        name = n["name"]
        if name.startswith("6 wheel "):
            x, _, z = n["translation"]
            groups[(0 if x > 0 else 3) + round((z - 0.077) / 0.223)].append(i)
        elif name in ("Core", "Flap"):
            groups[7 if n["translation"][1] > 0.2 else 8].append(i)
        elif name.startswith(('4" OD', "KB-26012:")):
            groups[6].append(i)
    for group, shaft in zip(groups[6:], [17, 49, 263, 135]):
        if doc["nodes"][shaft]["name"] != "KB-26002: Roller Shaft":
            raise ValueError("Review KitBot shaft mapping")
        group.append(shaft)
    if list(map(len, groups)) != [2] * 6 + [4, 9, 9, 1]:
        raise ValueError("Review KitBot mesh mapping")
    moving = {i for group in groups for i in group}
    fixed = [i for i, n in enumerate(doc["nodes"]) if "mesh" in n and i not in moving]

    def export(path, ids):
        # Repack only the referenced accessors. Keeping the full buffer in every
        # component would transfer the same 20 MB ten additional times.
        out = {k: doc[k] for k in ("asset", "materials")}
        out.update(
            nodes=[],
            meshes=[],
            accessors=[],
            bufferViews=[],
            scene=0,
            scenes=[{"nodes": list(range(len(ids)))}],
        )
        payload = bytearray()
        remap = {}

        def copy_accessor(index):
            if index in remap:
                return remap[index]
            a = doc["accessors"][index]
            view = doc["bufferViews"][a["bufferView"]]
            start = view["byteOffset"] + a["byteOffset"]
            stride = view.get("byteStride") or {5123: 2, 5125: 4}[a["componentType"]]
            length = stride * a["count"]
            payload.extend(bytes(-len(payload) % 4))
            new = len(remap)
            out["bufferViews"].append(
                dict(view, byteOffset=len(payload), byteLength=length)
            )
            out["accessors"].append(dict(a, bufferView=new, byteOffset=0))
            payload.extend(binary[start : start + length])
            remap[index] = new
            return new

        for i in ids:
            node = doc["nodes"][i]
            mesh = doc["meshes"][node["mesh"]]
            out["nodes"].append(dict(node, mesh=len(out["meshes"])))
            primitives = [
                dict(
                    p,
                    indices=copy_accessor(p["indices"]),
                    attributes={
                        k: copy_accessor(v) for k, v in p["attributes"].items()
                    },
                )
                for p in mesh["primitives"]
            ]
            out["meshes"].append(dict(mesh, primitives=primitives))
        payload.extend(bytes(-len(payload) % 4))
        out["buffers"] = [{"byteLength": len(payload)}]
        text = json.dumps(out, separators=(",", ":")).encode()
        text += b" " * (-len(text) % 4)
        path.write_bytes(
            struct.pack(
                "<4sIII4s",
                b"glTF",
                2,
                28 + len(text) + len(payload),
                len(text),
                b"JSON",
            )
            + text
            + struct.pack("<I4s", len(payload), b"BIN\0")
            + payload
        )

    export(folder / "model.glb", fixed)
    for i, group in enumerate(groups):
        export(folder / f"model_{i}.glb", group)
        cfg["components"].append(
            {"zeroedRotations": cfg["rotations"], "zeroedPosition": cfg["position"]}
        )
    (folder / "config.json").write_text(json.dumps(cfg))
