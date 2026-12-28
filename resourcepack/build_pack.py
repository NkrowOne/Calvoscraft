#!/usr/bin/env python3
"""
Generador del Resource Pack oficial ligero de CALVOSCRAFT (Minecraft 26.3)
a partir del logotipo oficial en assets/calvoscraft-logo.png.

Genera:
  - assets/server-icon.png (64x64) -> Icono oficial para la lista de servidores
  - resourcepack/src/pack.png (128x128) -> Icono del Resource Pack
  - resourcepack/src/assets/calvoscraft/textures/font/logo.png (512x112) -> Glifo \uE000 (Logo al iniciar sesión)
  - resourcepack/src/assets/calvoscraft/textures/font/badge.png (160x35) -> Glifo \uE001 (Insignia en chat)
  - resourcepack/dist/calvoscraft-rp.zip (+ .sha1 determinista)
"""
import hashlib
import json
import zipfile
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ASSETS_DIR = ROOT / "assets"
MASTER_LOGO = ASSETS_DIR / "calvoscraft-logo.png"
RP_SRC = ROOT / "resourcepack" / "src"
RP_DIST = ROOT / "resourcepack" / "dist"


def load_master() -> Image.Image:
    if not MASTER_LOGO.exists():
        raise FileNotFoundError(f"No se encontró el logo maestro en {MASTER_LOGO}")
    return Image.open(MASTER_LOGO).convert("RGBA")


def save_optimized_png(img: Image.Image, path: Path, colors: int = 256) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    # Cuantización RGBA de alta calidad para mantener el zip muy ligero (< 45 KB)
    quantized = img.quantize(colors=colors, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).convert("RGBA")
    # Asegurar que el último píxel inferior derecho tenga alpha mínimo 1 para que el BitmapProvider
    # de Minecraft no recorte columnas y centre exactamente el glifo \uE000 en pantalla.
    px = quantized.load()
    w, h = quantized.size
    if px[w - 1, h - 1][3] == 0:
        px[w - 1, h - 1] = (0, 0, 0, 1)
    if px[0, h - 1][3] == 0:
        px[0, h - 1] = (0, 0, 0, 1)
    quantized.save(path, format="PNG", optimize=True)


def generate_font_logos(master: Image.Image) -> None:
    # 1. Logo principal HD (512x112) mostrado en mitad de la pantalla al iniciar sesión (\uE000)
    logo_w = 512
    logo_h = round(master.height * (logo_w / master.width))
    logo_img = master.resize((logo_w, logo_h), Image.Resampling.LANCZOS)
    save_optimized_png(logo_img, RP_SRC / "assets" / "calvoscraft" / "textures" / "font" / "logo.png", colors=256)

    # 2. Insignia compacta (160x35) para prefijos de mensajes de EasyAuth y bienvenida (\uE001)
    badge_w = 160
    badge_h = round(master.height * (badge_w / master.width))
    badge_img = master.resize((badge_w, badge_h), Image.Resampling.LANCZOS)
    save_optimized_png(badge_img, RP_SRC / "assets" / "calvoscraft" / "textures" / "font" / "badge.png", colors=128)


def build_square_icon(master: Image.Image, size: int) -> Image.Image:
    """
    Compone un icono cuadrado (64x64 o 128x128) usando las piezas del logo oficial:
    Corona dorada arriba + 'CALVOS' en oro + 'CRAFT' en piedra debajo sobre fondo obsidiana.
    """
    w, h = master.size
    # Coordenadas proporcionales sobre el master (960x209)
    crown_top_end = int(h * 0.345)
    crown_crop = master.crop((int(w * 0.41), 0, int(w * 0.575), crown_top_end))
    crown_bbox = crown_crop.getbbox()
    if crown_bbox:
        crown_crop = crown_crop.crop(crown_bbox)

    # 'CALVOS' termina exactamente en x=0.544 (borde oscuro compartido con la 'C' de 'CRAFT')
    split_x = int(w * 0.544)
    calvos_crop = master.crop((0, crown_top_end - 2, split_x, h))
    if calvos_crop.getbbox():
        calvos_crop = calvos_crop.crop(calvos_crop.getbbox())

    craft_crop = master.crop((split_x, crown_top_end - 2, w, h))
    if craft_crop.getbbox():
        craft_crop = craft_crop.crop(craft_crop.getbbox())

    # Lienzo cuadrado de alta resolución (256x256) para luego muestrear con LANCZOS al tamaño exacto
    work_sz = 256
    canvas = Image.new("RGBA", (work_sz, work_sz), (18, 16, 26, 255))
    draw = ImageDraw.Draw(canvas)

    # Degradado vertical obsidiana + viñeta sutil
    for yy in range(work_sz):
        t = yy / (work_sz - 1)
        r = int(26 * (1 - t) + 12 * t)
        g = int(22 * (1 - t) + 10 * t)
        b = int(38 * (1 - t) + 18 * t)
        draw.line([(0, yy), (work_sz - 1, yy)], fill=(r, g, b, 255))

    # Marco dorado pixelado estilo Minecraft
    b_w = 8
    draw.rectangle([0, 0, work_sz - 1, work_sz - 1], outline=(245, 190, 42, 255), width=b_w)
    draw.rectangle([b_w, b_w, work_sz - 1 - b_w, work_sz - 1 - b_w], outline=(70, 48, 14, 255), width=4)

    # Escalar y centrar Corona, CALVOS y CRAFT
    crown_w = int(work_sz * 0.42)
    crown_h = round(crown_crop.height * (crown_w / crown_crop.width))
    crown_rs = crown_crop.resize((crown_w, crown_h), Image.Resampling.LANCZOS)

    calvos_w = int(work_sz * 0.86)
    calvos_h = round(calvos_crop.height * (calvos_w / calvos_crop.width))
    calvos_rs = calvos_crop.resize((calvos_w, calvos_h), Image.Resampling.LANCZOS)

    craft_w = int(work_sz * 0.84)
    craft_h = round(craft_crop.height * (craft_w / craft_crop.width))
    craft_rs = craft_crop.resize((craft_w, craft_h), Image.Resampling.LANCZOS)

    gap1 = 6
    gap2 = 6
    total_h = crown_h + gap1 + calvos_h + gap2 + craft_h
    start_y = (work_sz - total_h) // 2

    canvas.alpha_composite(crown_rs, ((work_sz - crown_w) // 2, start_y))
    canvas.alpha_composite(calvos_rs, ((work_sz - calvos_w) // 2, start_y + crown_h + gap1))
    canvas.alpha_composite(craft_rs, ((work_sz - craft_w) // 2, start_y + crown_h + gap1 + calvos_h + gap2))

    return canvas.resize((size, size), Image.Resampling.LANCZOS)


def write_metadata() -> None:
    # Minecraft 26.3 Resource Pack format = 97.1
    mcmeta = {
        "pack": {
            "description": "§6§lCALVOSCRAFT §7- Pack Oficial (26.3)",
            "min_format": 97,
            "max_format": [97, 1],
        }
    }
    (RP_SRC / "pack.mcmeta").write_text(json.dumps(mcmeta, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    # Glifos personalizados:
    #  - \uE000 -> Logo grande oficial (centrado en /title al iniciar sesión)
    #  - \uE001 -> Insignia compacta del logo oficial para líneas de chat
    font_json = {
        "providers": [
            {
                "type": "bitmap",
                "file": "calvoscraft:font/logo.png",
                "ascent": 28,
                "height": 48,
                "chars": ["\uE000"],
            },
            {
                "type": "bitmap",
                "file": "calvoscraft:font/badge.png",
                "ascent": 9,
                "height": 11,
                "chars": ["\uE001"],
            },
        ]
    }
    font_path = RP_SRC / "assets" / "minecraft" / "font" / "default.json"
    font_path.parent.mkdir(parents=True, exist_ok=True)
    font_path.write_text(json.dumps(font_json, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def build_zip() -> str:
    RP_DIST.mkdir(parents=True, exist_ok=True)
    zip_path = RP_DIST / "calvoscraft-rp.zip"
    files = sorted(p for p in RP_SRC.rglob("*") if p.is_file())
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for file_path in files:
            rel = file_path.relative_to(RP_SRC).as_posix()
            info = zipfile.ZipInfo(rel, date_time=(2026, 12, 28, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            zf.writestr(info, file_path.read_bytes())

    sha1 = hashlib.sha1(zip_path.read_bytes()).hexdigest()
    (RP_DIST / "calvoscraft-rp.zip.sha1").write_text(sha1 + "\n", encoding="utf-8")
    size_kb = zip_path.stat().st_size / 1024.0
    print(f"Built {zip_path} ({size_kb:.2f} KB) | SHA1={sha1}")
    return sha1


if __name__ == "__main__":
    master_img = load_master()
    generate_font_logos(master_img)
    icon_64 = build_square_icon(master_img, 64)
    icon_64.save(ASSETS_DIR / "server-icon.png", format="PNG", optimize=True)
    icon_128 = build_square_icon(master_img, 128)
    icon_128.save(RP_SRC / "pack.png", format="PNG", optimize=True)
    write_metadata()
    build_zip()
