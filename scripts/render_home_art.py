#!/usr/bin/env python3
"""Render the home screen's card art with headless Blender: the real models on the real stage,
under the studio the app lights them with, path traced.

Usage:
    /Applications/Blender.app/Contents/MacOS/Blender --background --python scripts/render_home_art.py [-- NAME ...]

NAME is learn, sandbox, game, sandbox_wide or game_wide; with none it renders them all. Needs
`cwebp` on the PATH. The first three are for the three tall cards a new player sees, the wide ones
for the two that are left once the lesson is done. Each is dark at the top left, where the title
and blurb go, and is cropped to its card from the bottom right.
"""

from __future__ import annotations

import math
import subprocess
import sys
import tempfile
from pathlib import Path

import bpy
from mathutils import Matrix, Vector

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
OUT_DIR = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
TALL = (960, 1040)
WIDE = (1280, 800)
SAMPLES = 96
TOOLS = ("TensionWrench", "HookPick", "RakePick")


def yup(x: float, y: float, z: float) -> Vector:
    """A point in the app's glTF space, Y up, in Blender's."""
    return Vector((x, -z, y))


def begin() -> bpy.types.Scene:
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = SAMPLES
    scene.cycles.use_denoising = True
    scene.cycles.sample_clamp_indirect = 6.0
    scene.render.image_settings.file_format = "PNG"
    scene.render.image_settings.color_mode = "RGB"
    scene.view_settings.view_transform = "AgX"
    scene.view_settings.look = "AgX - Medium High Contrast"

    world = bpy.data.worlds.new("Studio")
    scene.world = world
    nodes, links = world.node_tree.nodes, world.node_tree.links
    nodes.clear()
    out = nodes.new("ShaderNodeOutputWorld")
    # The studio lights the scene and shows in the metal, but the camera sees the dark.
    mix = nodes.new("ShaderNodeMixShader")
    path = nodes.new("ShaderNodeLightPath")
    dark = nodes.new("ShaderNodeBackground")
    dark.inputs["Color"].default_value = (0.004, 0.005, 0.007, 1.0)
    lit = nodes.new("ShaderNodeBackground")
    lit.inputs["Strength"].default_value = 0.9
    env = nodes.new("ShaderNodeTexEnvironment")
    env.image = bpy.data.images.load(str(ASSETS / "environments" / "studio.hdr"))
    links.new(env.outputs["Color"], lit.inputs["Color"])
    links.new(path.outputs["Is Camera Ray"], mix.inputs[0])
    links.new(lit.outputs[0], mix.inputs[1])
    links.new(dark.outputs[0], mix.inputs[2])
    links.new(mix.outputs[0], out.inputs["Surface"])
    return scene


def add_stage() -> None:
    bpy.ops.import_scene.gltf(filepath=str(ASSETS / "models" / "stage.glb"))
    bench = bpy.data.objects["Bench"]
    # A path tracer makes its own reflections: the top is simply polished black.
    stone = bpy.data.materials.new("Stone")
    bsdf = next(n for n in stone.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
    bsdf.inputs["Base Color"].default_value = (0.006, 0.0065, 0.008, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.11
    bsdf.inputs["IOR"].default_value = 1.45
    bench.data.materials.clear()
    bench.data.materials.append(stone)
    backdrop = bpy.data.objects["Backdrop"]
    backdrop.visible_diffuse = backdrop.visible_glossy = backdrop.visible_shadow = False


def add_lock(name: str, at: tuple[float, float] = (0.0, 0.0), turn: float = 0.0, tools: bool = False) -> dict[str, bpy.types.Object]:
    """Stands a lock on the bench at (x, z), turned about its height. Returns its parts by node name."""
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=str(ASSETS / "models" / name))
    new = [o for o in bpy.data.objects if o not in before]
    parts = {o.name.split(".")[0]: o for o in new}
    if not tools:
        for tool in TOOLS:
            parts[tool].hide_render = True
    parts["RakePick"].hide_render = True
    bpy.context.view_layer.update()
    place = Matrix.Translation(yup(at[0], 0.0, at[1])) @ Matrix.Rotation(math.radians(turn), 4, "Z")
    for obj in new:
        if obj.parent is None:
            obj.matrix_world = place @ obj.matrix_world
    return parts


def area(at: Vector, look: Vector, energy: float, size: float, color: tuple[float, float, float]) -> None:
    data = bpy.data.lights.new("Area", type="AREA")
    data.energy, data.size, data.color = energy, size, color
    lamp = bpy.data.objects.new("Area", data)
    lamp.location = at
    lamp.rotation_euler = (look - at).to_track_quat("-Z", "Y").to_euler()
    lamp.visible_camera = False
    bpy.context.collection.objects.link(lamp)


def camera(eye: Vector, look: Vector, lens: float, focus: Vector, fstop: float, shift: tuple[float, float] = (0.0, 0.0)) -> None:
    data = bpy.data.cameras.new("Cam")
    data.lens = lens
    data.shift_x, data.shift_y = shift
    data.dof.use_dof = True
    # The models are ten times life size, and so is the blur.
    data.dof.focus_distance = (focus - eye).length
    data.dof.aperture_fstop = fstop
    cam = bpy.data.objects.new("Cam", data)
    cam.location = eye
    cam.rotation_euler = (look - eye).to_track_quat("-Z", "Y").to_euler()
    bpy.context.collection.objects.link(cam)
    bpy.context.scene.camera = cam


def learn() -> None:
    """One lock, close, with the pick and the wrench going in: your first."""
    add_lock("laminated_padlock.glb", tools=True)
    area(yup(1.0, 1.3, 0.9), yup(0, 0.1, 0), 14.0, 0.7, (1.0, 0.86, 0.68))
    area(yup(-1.2, 0.7, -0.9), yup(0, 0.2, 0), 12.0, 0.5, (0.62, 0.78, 1.0))
    camera(yup(1.19, 0.60, 1.00), yup(0, 0.13, 0), 50, yup(0.10, 0.08, 0.05), 0.8, shift=(-0.15, 0.20))


def every_lock() -> None:
    """The whole bench: every lock, the trainer in front."""
    add_lock("cutaway_padlock.glb", at=(0.10, 0.22), turn=4)
    add_lock("brass_padlock.glb", at=(-0.38, -0.16), turn=14)
    add_lock("alloy_5pin_padlock.glb", at=(0.42, -0.30), turn=-8)
    add_lock("laminated_padlock.glb", at=(-0.12, -0.66), turn=8)
    area(yup(1.2, 1.6, 1.2), yup(0, 0.1, 0), 24.0, 0.9, (1.0, 0.86, 0.68))
    area(yup(-1.6, 0.9, -1.0), yup(0, 0.2, 0), 26.0, 0.7, (0.62, 0.78, 1.0))


def sandbox() -> None:
    every_lock()
    camera(yup(1.30, 0.66, 1.55), yup(0.02, 0.10, -0.10), 50, yup(0.20, 0.08, 0.30), 0.9, shift=(-0.03, 0.17))


def sandbox_wide() -> None:
    every_lock()
    camera(yup(1.30, 0.66, 1.55), yup(0.02, 0.10, -0.10), 36, yup(0.20, 0.08, 0.30), 0.9, shift=(-0.17, 0.10))


def blind_lock() -> None:
    """The keyway face in the dark, edged with light: all a blind round shows you."""
    add_lock("alloy_5pin_padlock.glb", tools=True)
    bpy.context.scene.world.node_tree.nodes["Background.001"].inputs["Strength"].default_value = 0.20
    area(yup(-1.0, 0.9, -0.7), yup(0, 0.2, 0), 26.0, 0.35, (0.60, 0.76, 1.0))
    area(yup(1.1, 0.8, -0.5), yup(0, 0.2, 0), 22.0, 0.35, (1.0, 0.70, 0.36))
    area(yup(-0.35, 0.95, 1.2), yup(0, 0.0, 0.1), 2.4, 0.3, (1.0, 0.86, 0.70))


def game() -> None:
    blind_lock()
    camera(yup(-0.92, 0.46, 1.73), yup(0, 0.14, 0), 50, yup(0.0, 0.0, 0.14), 0.8, shift=(-0.21, 0.21))


def game_wide() -> None:
    blind_lock()
    camera(yup(-0.92, 0.46, 1.73), yup(0, 0.14, 0), 42, yup(0.0, 0.0, 0.14), 0.8, shift=(-0.25, 0.09))


SHOTS = {
    "learn": (learn, TALL),
    "sandbox": (sandbox, TALL),
    "game": (game, TALL),
    "sandbox_wide": (sandbox_wide, WIDE),
    "game_wide": (game_wide, WIDE),
}


def main() -> None:
    names = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    for name in names or SHOTS:
        scene = begin()
        add_stage()
        shot, (scene.render.resolution_x, scene.render.resolution_y) = SHOTS[name]
        shot()
        png = Path(tempfile.mkdtemp()) / f"home_{name}.png"
        scene.render.filepath = str(png)
        bpy.ops.render.render(write_still=True)
        out = OUT_DIR / f"home_{name}.webp"
        subprocess.run(["cwebp", "-quiet", "-q", "84", str(png), "-o", str(out)], check=True)
        print(f"WROTE {out} ({out.stat().st_size / 1024:.0f} KiB)")


if __name__ == "__main__":
    main()
