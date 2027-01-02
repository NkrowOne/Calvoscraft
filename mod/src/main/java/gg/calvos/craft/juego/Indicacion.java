package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.red.GuiaPayload;
import java.util.Arrays;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que señala {@link Seguimiento}, también en el minimapa de quien lleva el modpack (cliente/GuiaMapa). Cada lugar, tienda o vecino tiene su icono:
 * los dibuja herramientas/generar_iconos_guia.py, y uno nuevo se añade allí con la misma clave que lleva aquí.
 */
public final class Indicacion {
	/** Para un sitio sin dibujo propio. */
	static final String PUNTO = "descubre";
	/** Las tiendas y los lugares cuyo dibujo tiene otro nombre. */
	private static final Map<String, String> LUGARES = Map.ofEntries(Map.entry("inmobiliaria", "venta"), Map.entry("paqueteria", "paquetes"), Map.entry("suerte", "ruleta"), Map.entry("barra", "ruleta"),
		Map.entry("podio", "clasificacion"), Map.entry("laureada", "concurso"), Map.entry("descartada", "calvomatica"),
		Map.entry("tejados", "juego_contrarreloj"), Map.entry("rio", "juego_contrarreloj"));
	/** Los sitios de las misiones, por su rótulo. */
	private static final Map<String, String> SITIOS = Map.ofEntries(Map.entry("NORIA", "noria"), Map.entry("TORRE CALVA", "torre"), Map.entry("SALA DE FIESTAS", "fiesta"),
		Map.entry("PELUQUERÍA (CERRADA)", "peluqueria"), Map.entry("MUSICALVOS", "instrumentos"), Map.entry("MUSEO DEL PEINE", "museo"), Map.entry("LIBRERÍA", "libro"),
		Map.entry("HOTEL IVY", "cama"), Map.entry("FUENTE", "fuente"), Map.entry("ESCUELA", "escuela"), Map.entry("CALVOS INC.", "oficinas"), Map.entry("CAFÉ BRILLO", "cafe"),
		Map.entry("BANCO DE PELO", "monedas"), Map.entry("TALLER", "taller"));
	private static final int DIRECCIONES = 16;

	private Indicacion() {
	}

	public static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(GuiaPayload.TYPE, GuiaPayload.STREAM_CODEC);
	}

	static String lugar(String clave) {
		return Arrays.stream(Monumento.values()).anyMatch(m -> m.clave.equals(clave)) ? "estatuas" : LUGARES.getOrDefault(clave, clave);
	}

	static String sitio(String rotulo) {
		return SITIOS.getOrDefault(rotulo, PUNTO);
	}

	static String vecino(String quien) {
		return quien.equals("ivy") || quien.equals("nube") ? quien : "vecino_" + quien;
	}

	/** El de su tienda, si atiende una. */
	static String tienda(String quien) {
		String puesto = Vecinos.puestoDe(quien);
		return puesto == null || puesto.contains("_") ? vecino(quien) : lugar(puesto);
	}

	private static double redondo(double angulo) {
		return Math.round(angulo * DIRECCIONES / (2 * Math.PI)) * 2 * Math.PI / DIRECCIONES;
	}

	/** Hacia dónde queda, en radianes y sin dar el punto: 0 es el sur, como al mirar. */
	static float hacia(ServerPlayer j, Vec3 sitio) {
		return (float) redondo(Math.atan2(j.getX() - sitio.x, sitio.z - j.getZ()));
	}

	/**
	 * Solo viaja por la red si ha cambiado.
	 *
	 * @param sitio adónde hay que ir, o null si a ninguna parte
	 * @param exacto si puede saber el punto; si no, solo hacia dónde queda, como con la flecha
	 * @return lo que ve ahora
	 */
	static GuiaPayload enviar(ServerPlayer j, GuiaPayload antes, String icono, Vec3 sitio, boolean exacto) {
		GuiaPayload p = GuiaPayload.NADA;
		if (sitio != null && exacto) {
			p = new GuiaPayload(icono, false, (int) Math.floor(sitio.x), (int) Math.floor(sitio.z));
		} else if (sitio != null) {
			double a = redondo(Math.atan2(sitio.z - j.getZ(), sitio.x - j.getX()));
			p = new GuiaPayload(icono, true, (int) Math.round(Math.cos(a) * 100), (int) Math.round(Math.sin(a) * 100));
		}
		if (p.equals(antes) || !ServerPlayNetworking.canSend(j, GuiaPayload.TYPE)) {
			return antes;
		}
		ServerPlayNetworking.send(j, p);
		return p;
	}
}
