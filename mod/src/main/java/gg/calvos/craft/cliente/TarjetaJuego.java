package gg.calvos.craft.cliente;

import gg.calvos.craft.red.ParticipantesPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

/**
 * La tarjeta de un juego que se está convocando: la invitación y, tras apuntarse, la confirmación con las caras de los participantes.
 * Sale pequeña y se amplía con la tecla; la de quien ya participa se vuelve a encoger con la misma. Detrás lleva la foto del juego.
 */
final class TarjetaJuego {
	private static final int ANCHO = Tarjetas.ANCHO, SOLA = 44, CON_CARAS = 76, CARA = 20, PASO = 24;
	/** En el detalle: las que llevan nombre, en dos columnas, y las demás, solo la cara. */
	private static final int CON_NOMBRE = 10, FILA = 25, POR_FILA = 11, MINI = 18, FILA_MINI = 22;
	/** Lo que tarda en aparecer una cara, lo que se separan las que llegan a la vez, lo que se lee quién ha llegado y lo que brilla la confirmación, en milisegundos. */
	private static final int SALTA = 420, ENTRE = 70, RECIEN = 2600, CONFIRMA = 1500;
	private static final int VERDE = 0xFF7CEBA0, ORO = 0xFFFFE08A, FONDO = 0xE60B1226;

	private static final class Alguien {
		final UUID id;
		final String nombre;
		final long desde;
		/** Dónde se ve en la fila pequeña: si alguien se va, las demás se deslizan. */
		float x = Float.NaN;

		Alguien(UUID id, String nombre, long desde) {
			this.id = id;
			this.nombre = nombre;
			this.desde = desde;
		}
	}

	private static List<Alguien> quienes = List.of();
	private static int minimo = 1;
	/** El último en llegar, y cuándo. */
	private static String recien = "";
	private static long llega;

	private TarjetaJuego() {
	}

	static void vaciar() {
		quienes = List.of();
		llega = 0;
	}

	static void recibir(ParticipantesPayload que) {
		long ahora = Util.getMillis();
		UUID yo = Minecraft.getInstance().getUser().getProfileId();
		var jugador = Minecraft.getInstance().player;
		if (jugador != null) {
			yo = jugador.getUUID();
		}
		List<Alguien> antes = quienes, son = new ArrayList<>();
		int nuevos = 0;
		for (var q : que.quienes()) {
			Alguien a = antes.stream().filter(x -> x.id.equals(q.id())).findFirst().orElse(null);
			if (a == null) {
				a = new Alguien(q.id(), q.nombre(), ahora + (long) ENTRE * nuevos++);
				if (!antes.isEmpty() && !q.id().equals(yo)) {
					recien = q.nombre();
					llega = ahora;
				}
			}
			son.add(q.id().equals(yo) ? 0 : son.size(), a); // Quien mira se ve en primer lugar: así sabe que está dentro.
		}
		if (llega == ahora && Tarjetas.participa()) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, 1.3F, 0.18F));
		}
		quienes = son;
		minimo = que.minimo();
	}

	/** @param k cuánto está ampliada, de 0 a 1. @return lo que ocupa de alto */
	static float dibujar(Pintor p, Tarjetas.Tarjeta t, float x, float y, float k, long ahora) {
		boolean participa = t.que.id().equals(Tarjetas.APUNTADO);
		List<String> detalle = participa ? List.of() : Tarjetas.partir(p, t.que.detalle(), ANCHO - 72);
		float corta = quienes.isEmpty() ? SOLA : CON_CARAS, larga = alto(detalle), alto = corta + (larga - corta) * k, alfa = p.alfa;
		p.caja(x - 1, y + 3, ANCHO + 2, alto + 1, 13, 0x55000000);
		p.caja(x, y, ANCHO, alto, 12, Tarjetas.PANEL, Tarjetas.PANEL2, false);
		if (Fotos.hay(t.que.figura())) {
			float foto = corta + (Tarjetas.CABECERA + 3 + 68 - corta) * k;
			p.foto(t.que.figura(), x + ANCHO * .30F, y, ANCHO * .70F, foto, 12, x + ANCHO * .97F, x + ANCHO * .76F, .6F - .22F * k);
			p.caja(x + ANCHO * .30F, y + foto - 26, ANCHO * .70F, 26, foto >= alto ? 12 : 0, 0x00131D38, foto >= alto ? 0xB0101830 : 0xF5131D38, false);
		}
		if (k < 1) {
			p.alfa = alfa * (1 - Math.min(1, k * 1.6F));
			pequena(p, t, x, y, participa, ahora);
		}
		if (k > 0) {
			p.alfa = alfa * Math.max(0, k * 1.6F - .6F);
			p.recortar(x, y, ANCHO, alto);
			grande(p, t, x, y, participa, detalle, ahora);
			p.sinRecortar();
		}
		p.alfa = alfa;
		if (participa) { // La confirmación: el borde se enciende y se queda en un verde tenue.
			float brilla = 1 - Math.clamp((ahora - t.llega) / (float) CONFIRMA, 0, 1);
			p.borde(x, y, ANCHO, alto, 12, 1 + brilla, con(VERDE, .45F + .55F * brilla));
		}
		return alto;
	}

	private static void pequena(Pintor p, Tarjetas.Tarjeta t, float x, float y, boolean participa, long ahora) {
		dibujo(p, t.que.figura(), x + 8, y + 5, 34, ahora);
		boolean caras = !quienes.isEmpty();
		float fin = x + ANCHO - 12;
		if (!caras) {
			fin -= tecla(p, t, fin, y + SOLA / 2F, "") + 8;
		}
		float cabe = fin - x - 50;
		p.texto("gruesa_15", p.recortar("gruesa_15", t.que.titulo(), cabe), x + 50, y + 21, Tarjetas.BLANCO);
		String falta = Tarjetas.segundos(t, ahora);
		if (ahora - llega < RECIEN && participa) {
			p.texto("gruesa_10", p.recortar("gruesa_10", recien + " se une", cabe), x + 50, y + 34, ORO);
		} else if (participa) {
			float tx = x + 50 + confirmado(p, t, x + 50, y + 34, "gruesa_10", ahora);
			p.texto("fina_10", " · Empieza en " + falta, tx, y + 34, Tarjetas.CLARO);
		} else {
			p.texto("fina_10", p.recortar("fina_10", "Empieza en " + falta + premio(t, caras), cabe), x + 50, y + 34, Tarjetas.CLARO);
		}
		if (!caras) {
			return;
		}
		p.caja(x + 12, y + 43, ANCHO - 24, 1, 0, 0x33C9DBF5);
		float ocupa = tecla(p, t, x + ANCHO - 12, y + 60, participa ? "Ver participantes" : "Ver el juego");
		int huecos = (int) ((ANCHO - 24 - ocupa - 10 + PASO - CARA) / PASO), n = quienes.size(), van = n <= huecos ? n : huecos - 1;
		for (int i = 0; i < van; i++) {
			Alguien a = quienes.get(i);
			float destino = i * PASO;
			a.x = Float.isNaN(a.x) || Math.abs(a.x - destino) < .5F ? destino : a.x + (destino - a.x) * .18F;
			cara(p, a, x + 12 + a.x, y + 50, CARA, ahora);
		}
		if (van < n) {
			String mas = "+" + (n - van);
			int w = Math.max(CARA + 4, p.mide("gruesa_10", mas) + 8);
			p.caja(x + 12 + van * PASO, y + 50, w, CARA, 6, 0xFF2B3C66);
			p.texto("gruesa_10", mas, x + 12 + van * PASO + (w - p.mide("gruesa_10", mas)) / 2F, y + 63.5F, Tarjetas.BLANCO);
		}
	}

	private static float alto(List<String> detalle) {
		return Tarjetas.CABECERA + 3 + 10 + Tarjetas.cuerpo(detalle) + 8 + lista() + Tarjetas.BOTON + 10;
	}

	/** Lo que mide la lista de participantes, con su separación. */
	private static float lista() {
		int n = quienes.size(), resto = Math.max(0, n - CON_NOMBRE);
		return n == 0 ? 0 : 24 + FILA * ((Math.min(n, CON_NOMBRE) + 1) / 2) + (resto == 0 ? 0 : 3 + FILA_MINI * ((resto + POR_FILA - 1) / POR_FILA)) + 5 + 9;
	}

	private static void grande(Pintor p, Tarjetas.Tarjeta t, float x, float y, boolean participa, List<String> detalle, long ahora) {
		int corte = t.que.apartado().indexOf(" · ");
		Tarjetas.cabecera(p, t, corte < 0 ? t.que.apartado() : t.que.apartado().substring(0, corte), x, y, ahora);
		float cuerpo = Tarjetas.cuerpo(detalle), cy = y + Tarjetas.CABECERA + 3 + 10;
		dibujo(p, t.que.figura(), x + 12, cy + (cuerpo - 44) / 2, 44, ahora);
		if (participa) {
			p.texto("gruesa_15", p.recortar("gruesa_15", t.que.titulo(), ANCHO - 72), x + 64, cy + 15, Tarjetas.BLANCO);
			confirmado(p, t, x + 64, cy + 29.5F, "gruesa_10", ahora);
			int faltan = minimo - quienes.size();
			p.texto("fina_12", faltan > 0 ? faltan == 1 ? "Falta un jugador para empezar." : "Faltan " + faltan + " jugadores para empezar." : "Viajarás a la partida al empezar.", x + 64, cy + 44, faltan > 0 ? ORO : Tarjetas.CLARO);
		} else {
			float ty = cy + (cuerpo - 15 * detalle.size() - 14) / 2 + 12;
			p.texto("gruesa_15", p.recortar("gruesa_15", t.que.titulo(), ANCHO - 72), x + 64, ty, Tarjetas.BLANCO);
			for (String l : detalle) {
				p.texto("fina_12", l, x + 64, ty += 15, Tarjetas.CLARO);
			}
		}
		float by = cy + cuerpo + 8;
		if (!quienes.isEmpty()) {
			participantes(p, x + 12, by, ahora);
			by += lista();
		}
		float medio = (ANCHO - 24 - 8) / 2F;
		Tarjetas.boton(p, Tarjetas.ACEPTAR, participa ? "Ocultar" : t.que.aceptar(), x + 12, by, medio, !participa, t.acepta != null && t.acepta);
		Tarjetas.boton(p, Tarjetas.RECHAZAR, t.que.rechazar(), x + 12 + medio + 8, by, medio, false, t.acepta != null && !t.acepta);
	}

	private static void participantes(Pintor p, float x, float y, long ahora) {
		float w = ANCHO - 24;
		int n = quienes.size();
		p.caja(x, y, w, lista() - 9, 9, FONDO);
		p.texto("gruesa_10", n == 1 ? "Participante" : "Participantes", x + 10, y + 16, Tarjetas.SUAVE);
		String van = String.valueOf(n);
		p.texto("gruesa_10", van, x + w - 10 - p.mide("gruesa_10", van), y + 16, Tarjetas.BLANCO);
		UUID yo = Minecraft.getInstance().player.getUUID();
		float medio = (w - 16 - 4) / 2;
		for (int i = 0; i < Math.min(n, CON_NOMBRE); i++) {
			Alguien a = quienes.get(i);
			boolean soy = a.id.equals(yo);
			float cx = x + 8 + (medio + 4) * (i % 2), cy = y + 24 + FILA * (i / 2);
			p.caja(cx, cy, medio, FILA - 3, 6, soy ? 0xFF1D4A3A : 0xFF17223D);
			cara(p, a, cx + 3, cy + 3, 16, ahora);
			p.texto("gruesa_10", p.recortar("gruesa_10", a.nombre, medio - 30), cx + 25, cy + 14.5F, soy ? VERDE : Tarjetas.BLANCO);
		}
		float my = y + 24 + FILA * ((Math.min(n, CON_NOMBRE) + 1) / 2) + 3;
		for (int i = CON_NOMBRE; i < n; i++) {
			int j = i - CON_NOMBRE;
			cara(p, quienes.get(i), x + 8 + FILA_MINI * (j % POR_FILA), my + FILA_MINI * (j / POR_FILA), MINI, ahora);
		}
	}

	/** «Participas», con su marca, que salta al confirmarse. @return lo que ocupa */
	private static float confirmado(Pintor p, Tarjetas.Tarjeta t, float x, float base, String letra, long ahora) {
		float k = salto((ahora - t.llega) / (float) SALTA);
		p.girar(x + 5, base - 3.5F, Math.max(.01F, k), 0);
		p.icono("hecho", 0, 0, 11, VERDE);
		p.soltar();
		return 14 + p.texto(letra, "Participas", x + 14, base, VERDE);
	}

	/** El dibujo del juego: se balancea y da un brinco cuando llega alguien. */
	private static void dibujo(Pintor p, String cual, float x, float y, int lado, long ahora) {
		float brinco = ahora - llega < 520 ? (float) Math.abs(Math.sin((ahora - llega) / 520F * Math.PI * 2)) * 5 * (1 - (ahora - llega) / 520F) : 0;
		p.girar(x + lado / 2F, y + lado / 2F + (float) Math.sin(ahora / 520F) * 1.2F - brinco, 1.12F, (float) Math.sin(ahora / 740F) * .075F);
		p.figura(cual, -lado / 2F, -lado / 2F, lado);
		p.soltar();
	}

	/** La cara de alguien. Al llegar cae desde arriba, se pasa un poco de tamaño y se asienta. */
	private static void cara(Pintor p, Alguien a, float x, float y, int lado, long ahora) {
		float k = (ahora - a.desde) / (float) SALTA;
		if (k <= 0) {
			return;
		}
		var conexion = Minecraft.getInstance().getConnection();
		var quien = conexion == null ? null : conexion.getPlayerInfo(a.id);
		var piel = (quien != null ? quien.getSkin() : DefaultPlayerSkin.get(a.id)).body().texturePath();
		if (k >= 1) {
			p.cara(piel, quien == null || quien.showHat(), x, y, lado, 4, Tarjetas.PANEL);
			return;
		}
		p.girar(x + lado / 2F, y + lado / 2F - 9 * (float) Math.sin(Math.PI * Math.min(1, k)), Math.max(.01F, salto(k)), 0);
		p.cara(piel, quien == null || quien.showHat(), -lado / 2F, -lado / 2F, lado, 4, 0);
		p.soltar();
	}

	/** De 0 a 1, pasándose un poco antes de asentarse. */
	private static float salto(float k) {
		k = Math.clamp(k, 0, 1) - 1;
		return 1 + 2.7F * k * k * k + 1.7F * k * k;
	}

	/** La tecla y lo que hace, centradas en esa altura. @return lo que ocupan */
	private static float tecla(Pintor p, Tarjetas.Tarjeta t, float fin, float centro, String hace) {
		float w = t.tecla == null ? 0 : Tarjetas.tecla(p, t.tecla, fin, centro - 8, Tarjetas.HUNDIDA, 0xFF7FB0E6, Tarjetas.BLANCO);
		if (w > 0 && !hace.isEmpty()) {
			int largo = p.mide("gruesa_10", hace);
			p.texto("gruesa_10", hace, fin - w - 7 - largo, centro + 3.5F, Tarjetas.BLANCO);
			w += 7 + largo;
		}
		return w;
	}

	/** Quién lo invita o lo que se gana, que es la primera frase del detalle, o cuántos van si no lo dice. */
	private static String premio(Tarjetas.Tarjeta t, boolean caras) {
		String primera = t.que.detalle().split("\\. ")[0];
		return primera.startsWith("Gana hasta") || primera.startsWith("Te invita") ? " · " + primera : caras ? " · " + cuantos() : "";
	}

	private static String cuantos() {
		return quienes.size() == 1 ? "1 participante" : quienes.size() + " participantes";
	}

	private static int con(int color, float alfa) {
		return Math.round(255 * alfa) << 24 | color & 0xFFFFFF;
	}
}
