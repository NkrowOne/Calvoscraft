package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.AmigosPayload;
import gg.calvos.craft.red.TumbasPayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.waypoints.Waypoint;
import net.minecraft.world.waypoints.WaypointStyleAsset;
import net.minecraft.world.waypoints.WaypointStyleAssets;

/**
 * Lo que en Java sale en el minimapa, en la barra de localización de quien no lo tiene: sus amigos, sus tumbas y el lugar que se le señala.
 * En Bedrock lleva los dibujos de su paquete (herramientas/generar_marcas_bedrock.py, red/ExtensionGeyser); en Java sin el modpack, los de Minecraft.
 */
public final class Localizador {
	/** Los dibujos: el punto de un amigo, la lápida y el estandarte. */
	public static final String AMIGO = "amigo", TUMBA = "tumba", DESTINO = "destino";
	private static final int CADA = 10, BLANCO = 0xFFFFFF;
	/** Los tics, desde que llega a un mundo, en los que Bedrock recibe otra vez todas: las que le llegan mientras carga las pierde, y no avisa de cuándo termina. */
	private static final List<Integer> OTRA_VEZ = List.of(60, 200, 600);
	/** El color de cada amigo: el del texto del juego, para que su ficha lo diga con el mismo. */
	private static final Punto[] PUNTOS = {
		new Punto("rojo", "&c", 0xFF5555), new Punto("verde", "&a", 0x55FF55), new Punto("amarillo", "&e", 0xFFFF55), new Punto("celeste", "&b", 0x55FFFF),
		new Punto("rosa", "&d", 0xFF55FF), new Punto("naranja", "&6", 0xFFAA00), new Punto("azul", "&9", 0x5555FF), new Punto("morado", "&5", 0xAA00AA)
	};
	private static final Map<UUID, Barra> BARRAS = new HashMap<>();

	private record Punto(String nombre, String codigo, int color) {
	}

	/** @param rumbo en radianes, si solo se puede saber hacia dónde queda */
	private record Marca(String dibujo, int color, BlockPos sitio, Float rumbo) {
		boolean mismoAspecto(Marca m) {
			return m != null && this.dibujo.equals(m.dibujo) && this.color == m.color && (this.rumbo == null) == (m.rumbo == null);
		}
	}

	private static final class Barra {
		final ServerGamePacketListenerImpl conexion;
		ResourceKey<Level> mundo;
		int llego;
		Map<UUID, Marca> marcas = Map.of();
		/** Qué amigos se ven, por la distancia. */
		Map<UUID, Boolean> cerca = Map.of();

		Barra(ServerPlayer j) {
			this.conexion = j.connection;
		}
	}

	private Localizador() {
	}

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % CADA != 3) {
			return;
		}
		BARRAS.keySet().removeIf(id -> s.getPlayerList().getPlayer(id) == null);
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (Amigos.conMapa(j) || !Sesion.iniciada(j)) {
				continue;
			}
			Barra b = BARRAS.get(j.getUUID());
			if (b == null || b.conexion != j.connection) {
				BARRAS.put(j.getUUID(), b = new Barra(j));
			}
			if (b.mundo != j.level().dimension()) { // Las que tenga son de otro mundo.
				poner(j, b, Map.of());
				b.mundo = j.level().dimension();
				b.llego = s.getTickCount();
			} else if (Bedrock.es(j) && OTRA_VEZ.contains(s.getTickCount() - b.llego)) {
				poner(j, b, Map.of());
			}
			boolean nada = b.mundo == CalvosCraft.LIMBO || Juegos.juega(j) || Bienvenida.ocupada(j);
			poner(j, b, nada ? Map.of() : marcas(j, b));
		}
	}

	private static Map<UUID, Marca> marcas(ServerPlayer j, Barra b) {
		Map<UUID, Marca> l = new HashMap<>();
		Seguimiento.Destino d = Seguimiento.destino(j);
		Map<UUID, Boolean> cerca = new HashMap<>();
		List<UUID> amigos = ordenados(j);
		for (int i = 0; i < amigos.size(); i++) {
			UUID id = amigos.get(i);
			if (!Amigos.alcanzable(j, id)) {
				continue;
			}
			ServerPlayer q = Amistades.conectado(id);
			boolean sale = AmigosPayload.aMediaDistancia(Math.hypot(q.getX() - j.getX(), q.getZ() - j.getZ()), b.cerca.get(id));
			cerca.put(id, sale);
			if (d != null && id.equals(d.amigo())) {
				l.put(id, new Marca(DESTINO, BLANCO, q.blockPosition(), null));
			} else if (sale) {
				l.put(id, new Marca(AMIGO, PUNTOS[i % PUNTOS.length].color, q.blockPosition(), null));
			}
		}
		b.cerca = cerca;
		for (TumbasPayload.Tumba t : TumbasCerca.de(j)) {
			if (t.sitio().dimension() == b.mundo) {
				l.put(UUID.nameUUIDFromBytes(("tumba" + t.sitio().pos().asLong()).getBytes()), new Marca(TUMBA, BLANCO, t.sitio().pos(), null));
			}
		}
		if (d != null && (d.amigo() == null || !l.containsKey(d.amigo()))) {
			Vec3 v = d.sitio();
			// Sin altura conocida, a la suya: si no, la barra lo mandaría hacia abajo.
			l.put(UUID.nameUUIDFromBytes("destino".getBytes()), d.exacto() ? new Marca(DESTINO, BLANCO, BlockPos.containing(v.x, v.y < 1 ? j.getY() : v.y, v.z), null)
				: new Marca(DESTINO, BLANCO, null, Indicacion.hacia(j, v)));
		}
		return l;
	}

	/** Solo viaja lo que cambia. */
	private static void poner(ServerPlayer j, Barra b, Map<UUID, Marca> ahora) {
		Map<UUID, Marca> antes = b.marcas;
		antes.forEach((id, m) -> {
			if (!m.mismoAspecto(ahora.get(id))) {
				j.connection.send(ClientboundTrackedWaypointPacket.removeWaypoint(id));
			}
		});
		ahora.forEach((id, m) -> {
			Marca era = antes.get(id);
			if (m.equals(era)) {
				return;
			}
			Waypoint.Icon icono = icono(j, m);
			if (m.mismoAspecto(era)) {
				j.connection.send(m.rumbo == null ? ClientboundTrackedWaypointPacket.updateWaypointPosition(id, icono, m.sitio) : ClientboundTrackedWaypointPacket.updateWaypointAzimuth(id, icono, m.rumbo));
			} else {
				j.connection.send(m.rumbo == null ? ClientboundTrackedWaypointPacket.addWaypointPosition(id, icono, m.sitio) : ClientboundTrackedWaypointPacket.addWaypointAzimuth(id, icono, m.rumbo));
			}
		});
		b.marcas = ahora;
	}

	private static Waypoint.Icon icono(ServerPlayer j, Marca m) {
		Waypoint.Icon i = new Waypoint.Icon();
		boolean propio = Bedrock.es(j), amigo = m.dibujo.equals(AMIGO);
		i.style = propio ? estilo(m.dibujo) : amigo ? WaypointStyleAssets.DEFAULT : WaypointStyleAssets.BOWTIE;
		i.color = Optional.of(propio || amigo ? m.color : m.dibujo.equals(TUMBA) ? 0xAAAAAA : 0xFFAA00);
		return i;
	}

	private static ResourceKey<WaypointStyleAsset> estilo(String dibujo) {
		return ResourceKey.create(WaypointStyleAssets.ROOT_ID, Identifier.fromNamespaceAndPath(CalvosCraft.ID, dibujo));
	}

	/** Siempre en el mismo orden, para que cada uno conserve su color. */
	private static List<UUID> ordenados(ServerPlayer j) {
		return Amistades.amigos(j.getUUID()).stream().sorted().toList();
	}

	/** «&aPunto verde», o null si ahora no sale en su barra. */
	static String punto(ServerPlayer j, UUID amigo) {
		Barra b = BARRAS.get(j.getUUID());
		Marca m = b == null ? null : b.marcas.get(amigo);
		if (m == null || !m.dibujo.equals(AMIGO)) {
			return null;
		}
		Punto p = PUNTOS[ordenados(j).indexOf(amigo) % PUNTOS.length];
		return p.codigo + "Punto " + p.nombre;
	}
}
