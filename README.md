<p align="center">
  <img src="assets/calvoscraft-logo.png" width="480" alt="CalvosCraft" />
</p>

# CalvosCraft

Servidor de Minecraft Java 26.3 (Fabric) para hasta 10 jugadores: ciudad propia, parcelas, voz por cercanía y supervivencia. Se entra con Minecraft de Java normal, con cuenta comprada o sin ella, y desde Bedrock (móvil, consola y Windows).

## Ponerlo en Skyway

1. Crea un servicio desde este repositorio. Usa el `Dockerfile` de la raíz, sin más ajustes de construcción.
2. **Volumen** montado en `/data`. Ahí están el mundo y las cuentas: sin él se pierde todo en cada despliegue.
3. **Memoria**: 6144 MB. **Margen al parar**: 120 segundos.
4. **Puertos**:
   - 25565 TCP: Java. Es el único imprescindible.
   - 24454 UDP: chat de voz.
   - 19132 TCP y UDP: Bedrock. Hacen falta los dos.
5. **Variables**:

| Variable | Valor |
|---|---|
| `EULA` | `true` si aceptas las [condiciones de Minecraft](https://aka.ms/MinecraftEULA). Obligatoria |
| `ADMINS` | Tu nick. Varios, separados por comas |
| `DISCORD_WEBHOOK_URL` | Opcional: canal al que contar quién entra, el chat y las muertes |
| `BEDROCK_DIRECCION` | Solo si Bedrock no conecta: `ip:puerto` públicos del 19132 UDP |
| `MEMORIA_JAVA_MB` | Opcional: solo si cambias la memoria del servicio |

6. Despliega. Está listo cuando sale `CalvosCraft listo` en el registro.

Pon en `ADMINS` solo cuentas compradas: un nick sin comprar es de quien lo registre primero. Quitar un nick de la lista no le quita el permiso; para eso, `/deop Nick`.

Si Skyway publica Bedrock en otro número, `BEDROCK_PUERTO` cambia el de dentro (TCP y UDP), `BEDROCK_PUERTO_UDP` solo el de UDP y `BEDROCK_MODO` la forma de conectar. Detalles en [servidor/BEDROCK.md](servidor/BEDROCK.md).

## Ponerlo con Docker

```bash
cp .env.example .env      # y pon EULA=true
docker compose up -d --build
docker compose logs -f
```

Abre en el router 25565 TCP, 24454 UDP y 19132 TCP y UDP.

## Dar órdenes

En el juego, con `/`. Desde fuera, en la terminal del contenedor (la respuesta sale en el registro):

```bash
docker exec calvoscraft orden "op TuNick"
```

El servidor se reinicia solo cada día a las 06:00. `/stop` también lo reinicia; para pararlo de verdad, páralo desde Skyway o con `docker compose stop`.

### Generar el mapa por adelantado (opcional)

Explorar va más suelto, pero tarda y ocupa disco. Está apagado; se lanza una vez, con el radio en bloques:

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

Haz copias del volumen de vez en cuando, y siempre antes de actualizar Minecraft: un mundo actualizado no vuelve atrás.

## Dónde está cada cosa

- `mod/`: el mod propio (ciudad, parcelas, menú).
- `mods/`: lista de mods con versiones fijas. En el repositorio no hay jars de terceros.
- `servidor/config/`: configuración de los mods.
- `despliegue/`: arranque, comprobación de salud y ajustes del servidor.
- `modpack/`: paquete opcional para jugadores, con voz, mapa y mejor rendimiento.
