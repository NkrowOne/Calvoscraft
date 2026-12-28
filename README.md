<p align="center">
  <img src="assets/calvoscraft-logo.png" width="540" alt="CALVOSCRAFT Logo" />
</p>

# ⚡ CALVOSCRAFT — Servidor Minecraft Fabric 26.3 en Docker

Servidor de Minecraft **Java Edition 26.3** sobre **Fabric** y **Java 25** (`itzg/minecraft-server:java25`), listo para clonar y desplegar con un solo comando. Incluye modo mixto (cuentas oficiales con autologin + cuentas no-premium con registro y sala **Limbo**), chat de voz por proximidad, herramientas de administración, generación de mundo mejorada y Resource Pack oficial ligero (~48 KB) con el logotipo de **CALVOSCRAFT** al iniciar sesión.

---

## 🚀 Instalación rápida desde GitHub

```bash
git clone https://github.com/NkrowOne/Calvoscraft.git
cd Calvoscraft
cp .env.example .env   # Opcional: edita MC_MEMORY, RCON_PASSWORD o MC_OPS
docker compose up -d
```

> **Puertos necesarios en el router / firewall del servidor:**
> - `25565/tcp` → Servidor Minecraft
> - `24454/udp` → Simple Voice Chat (chat de voz por proximidad)
> - *(El Resource Pack se descarga automáticamente por HTTPS desde este repositorio de GitHub, o localmente en `8085/tcp` si personalizas `RESOURCE_PACK_URL`).*

Para ver el arranque en directo o dar permisos de operador (`op`):
```bash
docker compose logs -f calvoscraft
docker exec calvoscraft rcon-cli op TuNick
```

---

## 📁 Estructura del proyecto

```text
Calvoscraft/
├── docker-compose.yml               # Orquestación de Minecraft (Fabric 26.3) + Nginx Resource Pack
├── .env.example                     # Plantilla de variables de entorno (RAM, puertos, RCON, OP)
├── assets/
│   ├── calvoscraft-logo.png         # Logotipo oficial maestro de CALVOSCRAFT
│   └── server-icon.png              # Icono 64x64 oficial para la lista multijugador
├── config/
│   ├── EasyAuth/                    # EasyAuth en español, autologin oficial y sala Limbo
│   │   ├── main.conf
│   │   ├── extended.conf
│   │   ├── storage.conf
│   │   ├── technical.conf
│   │   └── translation.conf
│   └── voicechat/
│       └── voicechat-server.properties
├── datapacks/
│   └── calvoscraft_core/            # Dimensión vacía calvoscraft:limbo + logo en pantalla al entrar
├── resourcepack/
│   ├── build_pack.py                # Generador determinista del Resource Pack y su hash SHA-1
│   ├── src/                         # Fuentes del Resource Pack (format 97.1 para 26.3)
│   └── dist/
│       ├── calvoscraft-rp.zip       # Resource Pack ligero (~47.5 KB)
│       └── calvoscraft-rp.zip.sha1
└── data/                            # Datos persistentes del servidor (ignorado en Git)
```

---

## 🔐 Modo Mixto + Autologin + Sala Limbo

A diferencia de servidores Paper/AuthMe antiguos donde se usaba `ONLINE_MODE=FALSE`, **EasyAuth en Fabric** implementa el modo mixto manteniendo `ONLINE_MODE=TRUE` junto con `ENFORCE_SECURE_PROFILE=FALSE`:

1. **Cuentas oficiales (Premium)**: EasyAuth verifica su UUID real con Mojang, completa el cifrado oficial y activa `premium-auto-login = true` (entran directamente con su skin oficial y sin escribir contraseña, protegidas contra suplantación con `prevent-offline-players-with-online-usernames = true`).
2. **Cuentas no-premium (Offline)**: EasyAuth intercepta el handshake antes del cifrado Mojang, les asigna UUID offline y las envía a la cápsula aislada de la dimensión vacía **`calvoscraft:limbo`**, ocultas entre sí con **Vanish**, invulnerables y con el inventario oculto hasta autenticarse con `/register <contraseña> <contraseña>` o `/login <contraseña>` (100 % en español).

---

## 🧩 Mods incluidos (Fabric 26.3)

Todos los mods del servidor son **server-side** (`client: optional/unsupported`), por lo que cualquier jugador puede entrar incluso con un cliente 26.3 vanilla (solo se recomienda instalar **Simple Voice Chat** en el cliente para usar el chat de voz):

- **Autenticación y Limbo**: `EasyAuth`, `Vanish`
- **Administración**:
  - `LuckPerms` (`/lp editor`)
  - `Ledger` (`/ledger inspect`, `/ledger rollback`)
  - `Solstice Essentials` (`/home`, `/sethome`, `/warp`, `/spawn`, `/rtp`, `/tpa`, `/tpaccept`, `/back`, `/trash`, `/ec`, `/invsee`, `/afk`) — *Nota: FTB aún no ha publicado una release oficial de FTB Essentials / FTB Library para Minecraft 26.3 (su última versión publicada es `26.1.2.5`); Solstice ofrece todos sus comandos en 26.3 sin obligar a instalar mods en el cliente.*
- **Diversión y Voz**: `Simple Voice Chat` (`24454/udp`), `AudioPlayer`
- **Exploración**: `Terralith`, `Nullscape`, `Explorify`, `Structory`, `Towns and Towers`
- **Calidad de vida y Optimización**: `Universal Graves` (tumbas al morir), `Leaves Be Gone` (caída rápida de hojas), `Lithium`, `FerriteCore`

---

## 🎨 Regenerar el Resource Pack si cambias el logo

Si sustituyes `assets/calvoscraft-logo.png`:
```bash
python3 resourcepack/build_pack.py
```
Actualiza `RESOURCE_PACK_SHA1` en `docker-compose.yml` con el nuevo SHA-1 impreso por el script y aplica cambios con `docker compose up -d`.
