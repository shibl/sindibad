#!/usr/bin/env python3
"""Build the two sea-map passengers as lit, solid meshes in their 2D artwork palettes."""
from math import cos, pi, sin, sqrt, tau
from pathlib import Path
import json
import struct

MODELS = Path(__file__).resolve().parents[1] / "app/src/main/assets/models/sea"


def linear_rgb(hex_color):
    channels = [int(hex_color[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return tuple(x / 12.92 if x < .04045 else ((x + .055) / 1.055) ** 2.4 for x in channels)


class Mesh:
    def __init__(self):
        self.points = []
        self.normals = []
        self.colors = []
        self.indices = []

    def oval(self, center, radius, color, *, tilt=0, rings=8, segments=12):
        base = len(self.points)
        shade = linear_rgb(color)

        def rotate(x, y, z):
            return (x * cos(tilt) - y * sin(tilt), x * sin(tilt) + y * cos(tilt), z)

        for ring in range(rings + 1):
            polar = pi * ring / rings
            for segment in range(segments):
                azimuth = tau * segment / segments
                unit = (sin(polar) * cos(azimuth), cos(polar), sin(polar) * sin(azimuth))
                point = rotate(*(u * r for u, r in zip(unit, radius)))
                normal = rotate(*(u / r for u, r in zip(unit, radius)))
                length = sqrt(sum(n * n for n in normal))
                self.points.append(tuple(a + b for a, b in zip(center, point)))
                self.normals.append(tuple(n / length for n in normal))
                self.colors.append(shade)

        for ring in range(rings):
            for segment in range(segments):
                row = base + ring * segments
                a, d = row + segment, row + (segment + 1) % segments
                b, c = a + segments, d + segments
                if ring > 0:
                    self.indices.extend((a, d, b))
                if ring < rings - 1:
                    self.indices.extend((d, c, b))

    def write(self, path):
        binary = bytearray()
        views = []
        accessors = []

        def pack(values, code, kind, target, bounds=False):
            flat = [n for value in values for n in value] if kind == "VEC3" else values
            data = struct.pack(f"<{len(flat)}{code}", *flat)
            view = {"buffer": 0, "byteOffset": len(binary), "byteLength": len(data), "target": target}
            accessor = {"bufferView": len(views), "componentType": 5126 if code == "f" else 5123,
                        "count": len(values), "type": kind}
            if bounds:
                accessor.update(min=list(map(min, zip(*values))), max=list(map(max, zip(*values))))
            views.append(view)
            accessors.append(accessor)
            binary.extend(data)
            binary.extend(b"\0" * (-len(binary) % 4))

        pack(self.points, "f", "VEC3", 34962, bounds=True)
        pack(self.normals, "f", "VEC3", 34962)
        pack(self.colors, "f", "VEC3", 34962)
        pack(self.indices, "H", "SCALAR", 34963)
        model = {
            "asset": {"version": "2.0"},
            "buffers": [{"byteLength": len(binary)}],
            "bufferViews": views,
            "accessors": accessors,
            "materials": [{"pbrMetallicRoughness": {"metallicFactor": 0, "roughnessFactor": .88}}],
            "meshes": [{"primitives": [{"attributes": {"POSITION": 0, "NORMAL": 1, "COLOR_0": 2},
                                        "indices": 3, "material": 0}]}],
            "nodes": [{"mesh": 0, "name": path.stem}],
            "scenes": [{"nodes": [0]}],
            "scene": 0,
        }
        content = json.dumps(model, separators=(",", ":")).encode()
        content += b" " * (-len(content) % 4)
        path.write_bytes(
            struct.pack("<4sII", b"glTF", 2, 28 + len(content) + len(binary))
            + struct.pack("<I4s", len(content), b"JSON") + content
            + struct.pack("<I4s", len(binary), b"BIN\0") + binary
        )


def passenger(yasmina):
    mesh = Mesh()
    oval = mesh.oval
    skin = "eab38a" if yasmina else "e3a878"
    cloth = "d0507e" if yasmina else "fbf1dc"
    pants = "1f6d78" if yasmina else "35508f"
    scarf = "f2c14e" if yasmina else "2f8a5f"
    band = "1f9aa0" if yasmina else "c7373f"
    hair = "2e1a10" if yasmina else "3a2215"
    for side in (-1, 1):
        oval((side * .132, .37, 0), (.125, .32, .133), pants, tilt=side * .06)
        oval((side * .145, .105, .048), (.13, .105, .19), "b8373a" if yasmina else "6e3a1a")
        oval((side * .301, .993, 0), (.102, .25, .11), cloth, tilt=-side * .29)
        oval((side * .363, .80, .018), (.086, .102, .086), skin)
    if yasmina:
        oval((0, .68, 0), (.34, .27, .203), cloth)
        oval((0, .527, 0), (.324, .10, .208), "fbf1dc")
        oval((0, 1.66, -.144), (.385, .439, .218), hair, rings=12)
    oval((0, .967, 0), (.296, .395, .196), cloth, rings=12, segments=16)
    if not yasmina:
        for side in (-1, 1):
            oval((side * .166, 1.00, .11), (.119, .313, .127), "b3303a")
            oval((side * .146, 1.05, .231), (.032, .057, .014), "f2c14e")
    oval((0, .751, 0), (.304, .087, .209), "7a4520")
    oval((0, .76, .205), (.070, .065, .037), "f2c14e")
    oval((0, 1.264, .022), (.243, .106, .165), scarf)
    oval((.05, 1.14, .172), (.073, .15, .035), scarf, tilt=.25)
    oval((0, 1.38, 0), (.12, .12, .113), skin)
    oval((0, 1.697, .025), (.357, .364, .296), skin, rings=14, segments=20)
    for side in (-1, 1):
        oval((side * .345, 1.69, .012), (.082, .095, .07), skin)
        oval((side * .344, 1.691, .072), (.034, .048, .012), "ad6654")
        oval((side * .135, 1.695, .285), (.079, .097, .038), "fffaf2")
        oval((side * .133, 1.684, .317), (.042, .061, .020), "5a3218")
        oval((side * .133, 1.683, .336), (.023, .036, .010), "1b0f08")
        oval((side * .133 - .014, 1.711, .344), (.014, .018, .006), "ffffff")
        oval((side * .136, 1.817, .274), (.081, .023, .025), hair, tilt=side * .09)
    oval((0, 1.606, .311), (.059, .058, .052), skin)
    oval((0, 1.496, .267), (.097, .027, .019), "8a2c2c")
    oval((0, 1.934, -.017), (.368, .221, .304), hair, rings=12, segments=20)
    oval((0, 1.899, .003), (.372, .064, .308), band, rings=8, segments=20)
    if yasmina:
        for i in range(7):
            oval((-.307 - .014 * sin(i), 1.421 - .061 * i, .09 + .01 * i), (.083, .075, .068), hair)
        oval((-.319, 1.017, .162), (.083, .043, .072), band)
        for i in range(5):
            angle = i * tau / 5
            oval((.268 + .06 * cos(angle), 1.927 + .06 * sin(angle), .23), (.047, .045, .031), "fffaf2")
        oval((.268, 1.927, .264), (.036, .036, .018), "f2c14e")
    else:
        oval((.366, 1.884, -.042), (.063, .062, .059), band)
        oval((.412, 1.824, -.048), (.042, .111, .027), band, tilt=.4)
    return mesh


if __name__ == "__main__":
    MODELS.mkdir(parents=True, exist_ok=True)
    for name in ("sindbad", "yasmina"):
        passenger(name == "yasmina").write(MODELS / f"passenger-{name}.glb")
