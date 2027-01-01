<p align="center">
  <img src="assets/calvoscraft-logo.png" width="480" alt="CalvosCraft" />
</p>

# CalvosCraft

Servidor de Minecraft Java 26.3 (Fabric) para hasta 30 jugadores: ciudad propia, parcelas, economía, premios, voz por cercanía y supervivencia. Se entra con Minecraft normal, con cuenta comprada o sin ella, y también desde Bedrock (móvil, consola y Windows).

<p align="center"><img src="web/publico/fotos/01-la-plaza.webp" width="720" alt="La plaza de CalvosCraft" /></p>

## Ponerlo en Skyway

1. Crea un servicio desde este repositorio. Usa el `Dockerfile` de la raíz, sin más ajustes de construcción.
2. **Volumen** montado en `/data` (Ajustes → Volúmenes persistentes). Ahí están el mundo y las cuentas: sin él se pierde todo en cada despliegue.
3. **Memoria**: 8192 MB y 4 núcleos, para 30 jugadores. **Gracia de parada (s)**: 240. Vacía son 30, y si el guardado no termina a tiempo se pierde lo último que se haya construido. **Comando al parar**: `aviso-parada`, para que los jugadores conectados reciban tres minutos de aviso antes de cada actualización.
4. **Puerto**: 25565 TCP, publicado también como 25565.
5. **Puertos adicionales** (en «Dirección interna»), y ábrelos en el cortafuegos de la máquina:

| Puerto | Para qué |
|---|---|
| 19132 TCP y 19132 UDP | Bedrock: hacen falta los dos |
| 24454 UDP | Chat de voz |

6. **Variables**:

| Variable | Valor |
|---|---|
| `EULA` | `true` si aceptas las [condiciones de Minecraft](https://aka.ms/MinecraftEULA). Obligatoria |
| `ADMINS` | Tu nick. Varios, separados por comas |
| `IP_PUBLICA` | Para Bedrock: la IP de la máquina, con números |
| `DISCORD_WEBHOOK_URL` | Opcional: canal al que contar quién entra, el chat y las muertes |
| `DISCORD_BOT_TOKEN` y `DISCORD_CHANNEL_ID` | Opcionales: para que lo que se escriba en un canal de Discord salga también en el chat del juego |
| `IVY_API_URL` e `IVY_API_KEY` | Opcionales: para que Ivy responda en el chat del juego con otro servicio. Sin ellas, responde a través de la Ivy de Discord si el juego está conectado (`/admin discord CÓDIGO`) y, si no, con lo que sabe |
| `MEMORIA_JAVA_MB` | Opcional, mejor sin poner: Java toma la memoria del servicio menos 2 GB. Si la pones, manda sobre ese cálculo |
| `AHORRO_CRIATURAS` | Opcional. Cuando el servidor no da abasto, las criaturas que están lejos de todos los jugadores van más despacio. Con `0`, van siempre igual |
| `CALVOSCRAFT_SONIDOS` | La clave de los sonidos con licencia ([mod/sonidos](mod/sonidos/LEEME.md)). En «Variables compartidas» del proyecto, porque la usan el juego y la web al construirse. Sin ella, suenan los sonidos del repositorio |

7. Despliega. Está listo cuando sale `CalvosCraft listo` en el registro.

Pon en `ADMINS` solo cuentas compradas: un nick sin comprar es de quien lo registre primero. Son administradores principales fijos: desde el juego nadie puede retirarlos ni bloquearlos. A los demás se les nombra y se les retira en `/admin` → Administradores. Quitar un nick de la lista no le quita el permiso; para eso, después de reiniciar, retíralo en ese mismo apartado.

La web es otro servicio del mismo repositorio, con `web/Dockerfile` ([instrucciones](web/LEEME.md)). Más sobre Bedrock en [servidor/BEDROCK.md](servidor/BEDROCK.md).

## Ponerlo con Docker

```bash
cp .env.example .env      # y pon EULA=true
docker compose up -d --build
docker compose logs -f
```

Abre en el router 25565 TCP, 19132 TCP y UDP, y 24454 UDP.

## Dar órdenes

En el juego, con `/`. Desde fuera, en la terminal del contenedor (la respuesta sale en el registro):

```bash
docker exec calvoscraft orden "op TuNick"
```

El servidor se reinicia solo cada día a las 06:00. Para reiniciarlo cuando quieras, usa `/reiniciar` (avisa durante un minuto), `/reiniciar 30` (los segundos que elijas) o `/reiniciar cancelar`. `/stop` lo reinicia sin avisar; para pararlo de verdad, páralo desde Skyway o con `docker compose stop`.

Si hay alguien conectado, antes de cada reinicio recibe un mensaje en el chat, un sonido y una cuenta atrás: 5 minutos en el diario y 3 minutos al publicar una versión nueva o al parar el servicio. Sin nadie conectado, no se espera. Los 3 minutos los da `aviso-parada`, el comando al parar de Skyway (`AVISO_ACTUALIZACION`, de 0 a 540 segundos): se ejecuta antes de la parada y, cuando esta llega, el mundo ya está guardado. Sin ese comando, o fuera de Skyway, el aviso es de 30 segundos (`AVISO_REINICIO`, de 0 a 60) y sale del margen de parada.

### Generar el mapa por adelantado (opcional)

Explorar va más suelto, pero tarda y ocupa disco. Se lanza una vez, con el radio en bloques:

```bash
docker exec calvoscraft orden "chunky radius 2000"
docker exec calvoscraft orden "chunky start"
```

Si se reinicia a medias, sigue con `chunky continue`.

## Qué cambia al desplegar

| Se actualiza | Se conserva |
|---|---|
| Minecraft, mods y mod propio | Mundo, inventarios y parcelas |
| `despliegue/server.properties`, en cada arranque | Cuentas (EasyAuth), permisos (LuckPerms) y claves de Bedrock |
| Los archivos de `servidor/config` que hayan cambiado en el repositorio | Los cambios hechos a mano en el resto |

Si un despliegue pisa un archivo de configuración cambiado a mano, el anterior queda en `/data/config-anterior`.

Nunca borres `/data/mods` ni `/data/config/floodgate`: ahí están los permisos y las claves.

### Copias de seguridad

Hay dos clases, las dos automáticas:

- **Periódicas**, con el juego en marcha: cada hora, si ha entrado alguien desde la anterior, en `/data/copias/horas`. Solo ocupan lo que ha cambiado. Se conservan las 12 últimas y la última de cada uno de los 7 últimos días con copias, hasta un máximo de 10 GB entre todas. `COPIAS_MINUTOS` cambia cada cuánto se hacen (`0` las desactiva) y `COPIAS_MAX_MB`, el máximo.
- **Antes de aplicar cada versión nueva**, con el juego cerrado: todo el volumen, en `/data/copias`. Se conservan las 3 últimas y la primera de cada uno de los 5 últimos días con copias.

Si falta espacio en el disco, se eliminan primero las periódicas más antiguas. Si ni así cabe la nueva, no se hace y se avisa en el registro.

Desde la terminal del contenedor:

```bash
restaurar                          # enseña las copias que hay
restaurar 2026-12-29_190552.tar    # cierra el juego, aplica esa copia y lo abre
restaurar 2026-12-29_201500        # lo mismo, con una copia periódica
```

Restaurar devuelve todo el servidor a ese momento, no solo una parcela. Lo que había antes queda en `/data/antes-de-restaurar`.

Estas copias están en el mismo disco que el mundo: guarda también alguna fuera de la máquina, y siempre antes de actualizar Minecraft, porque un mundo actualizado no vuelve atrás.

## Dónde está cada cosa

- `mod/`: el mod propio (ciudad, parcelas, economía, Calvomática, menús).
- `herramientas/`: los programas que construyen la ciudad y dibujan los gráficos.
- `mods/`: lista de mods con versiones fijas. En el repositorio no hay jars de terceros.
- `servidor/config/`: configuración de los mods.
- `despliegue/`: arranque, comprobación de salud y ajustes del servidor.
- `modpack/`: paquete opcional para jugadores, con voz, mapa y mejor rendimiento.
- `instalador/`: programa de Windows que instala ese paquete, lo comprueba y abre el juego.
- `RELEVO.md`: qué está hecho, qué falta y cómo seguir.
- `web/`: la página con la dirección, las fotos y la descarga del modpack.
