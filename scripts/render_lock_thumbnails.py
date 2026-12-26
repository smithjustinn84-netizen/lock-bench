#!/usr/bin/env python3
"""Render transparent 3/4 hero thumbnails for every lock .glb using headless Blender. Needs `cwebp`.

Usage:
    /Applications/Blender.app/Contents/MacOS/Blender --background --python scripts/render_lock_thumbnails.py
"""

from __future__ import annotations

import math
import subprocess
import tempfile
from pathlib import Path

import bpy
from mathutils import Vector

ROOT = Path(__file__).resolve().parent.parent
MODELS_DIR = ROOT / "app" / "src" / "main" / "assets" / "models"
HDR_PATH = ROOT / "app" / "src" / "main" / "assets" / "environments" / "studio.hdr"
OUT_DIR = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"

LOCKS = [
    ("laminated_padlock.glb", "thumb_lock_laminated.webp"),
    ("cutaway_padlock.glb", "thumb_lock_trainer.webp"),
    ("brass_padlock.glb", "thumb_lock_brass.webp"),
    ("alloy_5pin_padlock.glb", "thumb_lock_alloy5.webp"),
]

HIDE_PREFIXES = ("TensionWrench", "HookPick", "RakePick")


def clear_scene() -> None:
    bpy.ops.wm.read_factory_settings(use_empty=True)


def setup_world(scene: bpy.types.Scene) -> None:
    world = bpy.data.worlds.new("Studio")
    scene.world = world
    nodes = world.node_tree.nodes
    links = world.node_tree.links
    nodes.clear()

    out = nodes.new("ShaderNodeOutputWorld")
    bg = nodes.new("ShaderNodeBackground")
    bg.inputs["Strength"].default_value = 0.55

    env = nodes.new("ShaderNodeTexEnvironment")
    env.image = bpy.data.images.load(str(HDR_PATH))

    links.new(env.outputs["Color"], bg.inputs["Color"])
    links.new(bg.outputs["Background"], out.inputs["Surface"])


def setup_lights() -> None:
    # Crisp studio key + cool rim calibrated for dark gunmetal UI cards.
    key_data = bpy.data.lights.new("Key", type="AREA")
    key_data.energy = 3.6
    key_data.size = 1.5
    key = bpy.data.objects.new("Key", key_data)
    key.location = (1.1, -1.3, 1.4)
    key.rotation_euler = (math.radians(52), 0.0, math.radians(38))
    bpy.context.collection.objects.link(key)

    rim_data = bpy.data.lights.new("Rim", type="AREA")
    rim_data.energy = 4.0
    rim_data.size = 1.2
    rim = bpy.data.objects.new("Rim", rim_data)
    rim.location = (-1.1, 1.1, 1.0)
    rim.rotation_euler = (math.radians(60), 0.0, math.radians(-135))
    bpy.context.collection.objects.link(rim)

    # The front is polished and mirrors whatever stands across from the camera: give it a wide
    # card to look at, or it comes out black at the size the board shows it.
    card_data = bpy.data.lights.new("Card", type="AREA")
    card_data.energy = 9.0
    card_data.size = 2.4
    card = bpy.data.objects.new("Card", card_data)
    card.location = (-1.3, -1.65, -0.35)
    card.rotation_euler = (-card.location).to_track_quat("-Z", "Y").to_euler()
    bpy.context.collection.objects.link(card)


def render_lock(glb_name: str, out_name: str) -> None:
    clear_scene()
    scene = bpy.context.scene

    # Use Cycles CPU with low sample count + denoising, or EEVEE Next if available.
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = 48
    scene.cycles.use_denoising = True
    scene.render.resolution_x = 256
    scene.render.resolution_y = 256
    scene.render.resolution_percentage = 100
    scene.render.film_transparent = True
    scene.render.image_settings.file_format = "PNG"
    scene.render.image_settings.color_mode = "RGBA"
    scene.view_settings.view_transform = "AgX"
    scene.view_settings.look = "AgX - Medium High Contrast"
    scene.view_settings.exposure = 0.3

    setup_world(scene)
    setup_lights()

    bpy.ops.import_scene.gltf(filepath=str(MODELS_DIR / glb_name))

    # Hide the wrench and picks; keep only the padlock assembly.
    kept_meshes: list[bpy.types.Object] = []
    for obj in bpy.data.objects:
        if any(obj.name.startswith(p) for p in HIDE_PREFIXES):
            obj.hide_render = True
            obj.hide_viewport = True
            continue
        if obj.type == "MESH":
            kept_meshes.append(obj)

    # Compute world bounding box of the padlock.
    bpy.context.view_layer.update()
    pts: list[Vector] = []
    for obj in kept_meshes:
        for corner in obj.bound_box:
            pts.append(obj.matrix_world @ Vector(corner))

    min_v = Vector((min(p.x for p in pts), min(p.y for p in pts), min(p.z for p in pts)))
    max_v = Vector((max(p.x for p in pts), max(p.y for p in pts), max(p.z for p in pts)))
    center = (min_v + max_v) * 0.5
    extent = max_v - min_v
    radius = max(extent.x, extent.y, extent.z) * 0.5

    # Camera at classic 3/4 cutaway hero angle (showing front keyway + cutaway side).
    cam_data = bpy.data.cameras.new("ThumbCam")
    cam_data.type = "ORTHO"
    cam_data.ortho_scale = radius * 2.35
    cam = bpy.data.objects.new("ThumbCam", cam_data)
    bpy.context.collection.objects.link(cam)
    scene.camera = cam

    az = math.radians(38.0)   # swing to show both cutaway window & keyway face
    el = math.radians(16.0)
    dist = 2.0
    offset = Vector((
        dist * math.cos(el) * math.sin(az),
        -dist * math.cos(el) * math.cos(az),
        dist * math.sin(el),
    ))
    cam.location = center + offset
    direction = center - cam.location
    cam.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    out_path = OUT_DIR / out_name
    png = Path(tempfile.mkdtemp()) / "thumb.png"
    scene.render.filepath = str(png)
    bpy.ops.render.render(write_still=True)
    subprocess.run(["cwebp", "-quiet", "-q", "88", str(png), "-o", str(out_path)], check=True)
    print(f"Rendered {out_path}")


def main() -> None:
    for glb_name, out_name in LOCKS:
        render_lock(glb_name, out_name)


if __name__ == "__main__":
    main()
