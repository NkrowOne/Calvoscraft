package gg.calvos.craft.cliente;

import gg.calvos.craft.red.VotacionPayload;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

/**
 * La tarjeta de la votación del próximo juego (juego/Votacion). Sale pequeña y en silencio, y si no se amplía se retira sola: quien la deja pasar no vuelve a saber nada de esa partida.
 * Ampliada, cada juego tiene su tecla. A quien vota se le encoge, y al terminar vuelve a crecer para el sorteo: las papeletas, una por voto, pasan cada vez más despacio hasta la elegida.
 */
final class TarjetaVotacion {
	private static final int ANCHO = Tarjetas.ANCHO, PEQUENA = 44, FILA = 46, ENTRE = 6, SORTEO = 158;
	/** Lo que está a la vista sin ampliar, lo que tarda en encogerse después de votar y lo que se ve cada dibujo en la pequeña, en milisegundos. */
	private static final int VISTA = 20_000, VOTADA = 2200, CAMBIA = 1500, SALTA = 360, ENCOGE = 260;
	/** Las papeletas del sorteo: lo que miden, lo que se separan y las que pasan. */
	private static final int PAPEL = 58, PAPEL_ALTO = 62, PASO = 64, VUELTAS = 26;
	private static final int VERDE = 0xFF7CEBA0, ORO = 0xFFFFE08A;

	private static VotacionPayload que;
	/** Cuándo se acaba de votar, cuándo ha votado y cuándo ha empezado el sorteo. */
	private static long fin, votado, sorteo;
	/** La última papeleta que ha pasado por el centro: cada una suena una vez. */
	private static int pasada;

	private TarjetaVotacion() {
	}

	static void recibir(VotacionPayload v, long ahora) {
		if (v.mia() >= 0 && (que == null || que.mia() != v.mia())) {
			votado = ahora;
		}
		if (v.sale() >= 0 && (que == null || que.sale() < 0)) {
			sorteo = ahora;
			pasada = 0;
		}
		que = v;
		fin = ahora + v.quedan() * 50L;
	}

	static boolean votada() {
		return que != null && que.mia() >= 0;
	}

	static boolean sortea() {
		return que != null && que.sale() >= 0;
	}

	/** Hasta cuándo se queda: sin ampliar ni votar, un rato. */
	static long acaba(Tarjetas.Tarjeta t) {
		return t.abre == 0 && !votada() && !sortea() ? Math.min(fin, t.llega + VISTA) : fin;
	}

	/** Si está ampliada y se vota con sus teclas. */
	static boolean elige(Tarjetas.Tarjeta t) {
		return t.voto() && t.abre != 0 && !sortea();
	}

	static int opciones() {
		return que.opciones().size();
	}

	static void tic(Tarjetas.Tarjeta t, long ahora) {
		if (sortea()) {
			// Crece para el sorteo y se encoge al final, justo antes de dar paso a la tarjeta del juego.
			if (t.abre == 0 && ahora - sorteo < gira()) {
				t.abre = ahora;
			} else if (t.abre != 0 && ahora - sorteo > gira() + VotacionPayload.LEE * 50 - ENCOGE) {
				t.abre = 0;
				t.cierra = ahora;
			}
			int va = Math.round(paso(ahora));
			if (va != pasada && gira() > 0) {
				pasada = va;
				boolean ultima = va == VUELTAS;
				Minecraft.getInstance().getSoundManager().play(ultima ? SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.2F, .22F) : SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), 1.3F, .12F));
			}
		} else if (t.abre != 0 && votada() && ahora - Math.max(votado, t.abre) > VOTADA) {
			t.abre = 0;
			t.cierra = ahora;
		}
	}

	/** Lo que duran las vueltas, en milisegundos: con todos los votos iguales, nada. */
	private static int gira() {
		return (VotacionPayload.dura(que.papeletas()) - VotacionPayload.LEE) * 50;
	}

	/** Las papeletas que han pasado, cada vez más despacio. */
	private static float paso(long ahora) {
		if (gira() == 0) {
			return VUELTAS;
		}
		float k = 1 - Math.clamp((ahora - sorteo) / (float) gira(), 0, 1);
		return VUELTAS * (1 - k * k * k);
	}

	/** @param k cuánto está ampliada, de 0 a 1. @return lo que ocupa de alto */
	static float dibujar(Pintor p, Tarjetas.Tarjeta t, float x, float y, float k, long ahora) {
		List<String> nota = nota(p);
		float larga = sortea() ? SORTEO : alto(nota), alto = PEQUENA + (larga - PEQUENA) * k, alfa = p.alfa;
		p.caja(x - 1, y + 3, ANCHO + 2, alto + 1, 13, 0x55000000);
		p.caja(x, y, ANCHO, alto, 12, Tarjetas.PANEL, Tarjetas.PANEL2, false);
		if (k < 1) {
			p.alfa = alfa * (1 - Math.min(1, k * 1.6F));
			pequena(p, t, x, y, ahora);
		}
		if (k > 0) {
			p.alfa = alfa * Math.max(0, k * 1.6F - .6F);
			p.recortar(x, y, ANCHO, alto);
			if (sortea()) {
				sorteo(p, t, x, y, ahora);
			} else {
				opciones(p, t, x, y, nota, ahora);
			}
			p.sinRecortar();
		}
		p.alfa = alfa;
		if (votada()) {
			float brilla = 1 - Math.clamp((ahora - votado) / 1500F, 0, 1);
			p.borde(x, y, ANCHO, alto, 12, 1 + brilla, con(VERDE, .45F + .55F * brilla));
		}
		return alto;
	}

	private static void pequena(Pintor p, Tarjetas.Tarjeta t, float x, float y, long ahora) {
		boolean elegido = sortea() && ahora - sorteo >= gira();
		int n = que.opciones().size(), cual = elegido ? que.papeletas().get(que.sale()) : votada() ? que.mia() : (int) ((ahora - t.llega) / CAMBIA % n);
		float entra = votada() ? 1 : salto(((ahora - t.llega) % CAMBIA) / (float) SALTA);
		p.girar(x + 25, y + PEQUENA / 2F, Math.max(.01F, 1.1F * entra), (float) Math.sin(ahora / 740F) * .06F);
		p.figura("juego_" + que.opciones().get(cual).clave(), -17, -17, 34);
		p.soltar();
		float fin = x + ANCHO - 12;
		fin -= (t.tecla == null ? 0 : Tarjetas.tecla(p, t.tecla, fin, y + PEQUENA / 2F - 8, Tarjetas.HUNDIDA, 0xFF7FB0E6, Tarjetas.BLANCO)) + 8;
		float tx = x + 50, cabe = fin - tx;
		String titulo = elegido || votada() ? que.opciones().get(cual).nombre() : que.otra() ? "¿Otra partida?" : "Vota el próximo juego";
		p.texto("gruesa_15", p.recortar("gruesa_15", titulo, cabe), tx, y + 21, Tarjetas.BLANCO);
		String falta = segundos(ahora);
		if (votada()) {
			p.icono("hecho", tx + 5, y + 30.5F, 11, VERDE);
			tx += 14 + p.texto("gruesa_10", elegido ? "Participas" : "Tu voto", tx + 14, y + 34, VERDE);
			p.texto("fina_10", p.recortar("fina_10", elegido ? " · Empieza en " + falta : sortea() ? "" : " · Sorteo en " + falta, fin - tx), tx, y + 34, Tarjetas.CLARO);
		} else {
			p.texto("fina_10", p.recortar("fina_10", "Quedan " + falta + (que.premio() == 0 ? "" : " · Gana hasta ¤" + que.premio()), cabe), tx, y + 34, Tarjetas.CLARO);
		}
	}

	private static String segundos(long ahora) {
		return Math.max(0, (fin - ahora + 999) / 1000) + " s";
	}

	/** Lo que hay que saber antes de votar, si algo es distinto de lo de siempre. */
	private static List<String> nota(Pintor p) {
		String s = (que.otra() ? "Habrá otra partida con " + que.hacenFalta() + " votos o más. " : "") + (que.fuera() ? "Se juega en la ciudad: al votar, viajas allí." : "");
		return s.isEmpty() ? List.of() : Tarjetas.partir(p, s.trim(), ANCHO - 28);
	}

	private static float alto(List<String> nota) {
		return Tarjetas.CABECERA + 3 + 8 + (FILA + ENTRE) * que.opciones().size() + (nota.isEmpty() ? 0 : 15 * nota.size() + 10) + Tarjetas.BOTON + 10;
	}

	private static void opciones(Pintor p, Tarjetas.Tarjeta t, float x, float y, List<String> nota, long ahora) {
		Tarjetas.cabecera(p, t, que.otra() ? "¿Otra partida?" : "Vota el próximo juego", x, y, ahora);
		float by = y + Tarjetas.CABECERA + 3 + 8;
		for (int i = 0; i < que.opciones().size(); i++) {
			opcion(p, que.opciones().get(i), Tarjetas.TECLAS[i], i == que.mia(), x + 12, by, ahora);
			by += FILA + ENTRE;
		}
		if (!nota.isEmpty()) {
			by += 4;
			for (String l : nota) {
				p.texto("fina_12", l, x + 14, by + 9, Tarjetas.CLARO);
				by += 15;
			}
			by += 6;
		}
		Tarjetas.boton(p, Tarjetas.RECHAZAR, votada() ? "Salir de la lista" : "Ahora no", x + 12, by, ANCHO - 24, false, t.acepta != null && !t.acepta);
	}

	/** Un juego, con su tecla, su foto y las caras de quienes lo han votado; sin votos, de qué va. */
	private static void opcion(Pintor p, VotacionPayload.Opcion o, KeyMapping tecla, boolean mia, float x, float y, long ahora) {
		float w = ANCHO - 24;
		Tarjetas.pulsable(x, y, w, FILA, tecla);
		p.caja(x, y, w, FILA, 9, mia ? 0xFF1D3A4A : Tarjetas.CARTA);
		float tx = x + 81, cabe = w - 81 - (mia ? 62 : 10);
		if (Fotos.hay("juego_" + o.clave())) { // Empieza donde el texto acaba, para que se lea.
			float acaba = tx + Math.max(p.mide("gruesa_13", o.nombre()), p.mide("fina_10", o.breve()));
			float de = Math.clamp(acaba - 44, x + w * .42F, x + w * .64F), resto = x + w - de;
			p.foto("juego_" + o.clave(), de, y, resto, FILA, 9, x + w, de + resto * .55F, .62F);
		}
		int ancho = p.mide("gruesa_10", tecla.getTranslatedKeyMessage().getString()) + 12;
		Tarjetas.tecla(p, tecla, x + 8 + ancho, y + FILA / 2F - 8, Tarjetas.HUNDIDA, 0xFF7FB0E6, Tarjetas.BLANCO);
		p.figura("juego_" + o.clave(), x + 40, y + (FILA - 34) / 2F, 34);
		p.texto("gruesa_13", p.recortar("gruesa_13", o.nombre(), cabe), tx, y + 20, Tarjetas.BLANCO);
		int n = o.votan().size();
		if (n == 0) {
			p.texto("fina_10", p.recortar("fina_10", o.breve(), cabe), tx, y + 34, Tarjetas.CLARO);
		} else {
			String cuantos = n == 1 ? "1 voto" : n + " votos";
			int van = Math.min(n, 4);
			for (int i = 0; i < van; i++) {
				cara(p, o.votan().get(i), tx + 16 * i, y + 25, 13);
			}
			p.texto("fina_10", cuantos, tx + 16 * van + 2, y + 35, Tarjetas.CLARO);
		}
		if (mia) {
			float k = salto((ahora - votado) / (float) SALTA);
			int largo = p.mide("gruesa_10", "Tu voto") + 16;
			p.girar(x + w - 8 - largo / 2F, y + FILA / 2F, Math.max(.01F, k), 0);
			p.caja(-largo / 2F, -9, largo, 18, 9, 0xF00F3527);
			p.borde(-largo / 2F, -9, largo, 18, 9, 1, VERDE);
			p.texto("gruesa_10", "Tu voto", -largo / 2F + 8, 3.5F, VERDE);
			p.soltar();
			p.borde(x, y, w, FILA, 9, 1.5F, VERDE);
		}
	}

	private static void cara(Pintor p, UUID id, float x, float y, int lado) {
		var conexion = Minecraft.getInstance().getConnection();
		var quien = conexion == null ? null : conexion.getPlayerInfo(id);
		p.cara((quien != null ? quien.getSkin() : DefaultPlayerSkin.get(id)).body().texturePath(), quien == null || quien.showHat(), x, y, lado, 3, 0);
	}

	private static void sorteo(Pintor p, Tarjetas.Tarjeta t, float x, float y, long ahora) {
		List<Integer> urna = que.papeletas();
		int n = urna.size();
		float va = paso(ahora);
		boolean sale = ahora - sorteo >= gira();
		p.caja(x, y, ANCHO, Tarjetas.CABECERA, 12, Tarjetas.AZUL, Tarjetas.AZUL2, true);
		p.caja(x, y + Tarjetas.CABECERA - 13, ANCHO, 13, 0, Tarjetas.AZUL, Tarjetas.AZUL2, true);
		p.texto("gruesa_10", n == 1 ? "Sorteo" : "Sorteo entre " + n + " votos", x + 14, y + 17.5F, Tarjetas.CLARO);
		p.caja(x, y + Tarjetas.CABECERA, ANCHO, 3, 0, ORO, 0xFFFFC94A, true);

		float medio = x + ANCHO / 2F, py = y + Tarjetas.CABECERA + 14, desde = p.alfa;
		p.recortar(x + 1, y + Tarjetas.CABECERA + 3, ANCHO - 2, PAPEL_ALTO + 22);
		int centro = Math.round(va);
		for (int i = centro - 3; i <= centro + 3; i++) {
			// La de la última vuelta es la elegida: las demás se cuentan desde ella.
			VotacionPayload.Opcion o = que.opciones().get(urna.get(Math.floorMod(que.sale() + i - VUELTAS, n)));
			float px = medio + (i - va) * PASO, lejos = Math.min(1, Math.abs(px - medio) / (ANCHO * .56F));
			boolean elegida = sale && i == VUELTAS;
			p.alfa = desde * (elegida ? 1 : (1 - lejos * lejos) * (sale ? .55F : 1));
			float salta = elegida ? 1 + .12F * salto((ahora - sorteo - gira()) / (float) SALTA) : 1;
			p.girar(px, py + PAPEL_ALTO / 2F, salta, 0);
			if (elegida) {
				p.caja(-PAPEL / 2F, -PAPEL_ALTO / 2F, PAPEL, PAPEL_ALTO, 8, 0xFFFFE9A8, 0xFFF3BE45, false);
				p.borde(-PAPEL / 2F, -PAPEL_ALTO / 2F, PAPEL, PAPEL_ALTO, 8, 1.5F, 0xFFFFF3C4);
			} else {
				p.caja(-PAPEL / 2F, -PAPEL_ALTO / 2F, PAPEL, PAPEL_ALTO, 8, 0xFF22315A, 0xFF1A2646, false);
				p.borde(-PAPEL / 2F, -PAPEL_ALTO / 2F, PAPEL, PAPEL_ALTO, 8, 1, 0xFF2F4272);
			}
			p.figura("juego_" + o.clave(), -22, -22, 44);
			p.soltar();
		}
		p.alfa = desde;
		p.sinRecortar();

		float ty = py + PAPEL_ALTO + 24;
		VotacionPayload.Opcion ganador = que.opciones().get(urna.get(que.sale()));
		if (sale) {
			centrado(p, "gruesa_15", ganador.nombre(), medio, ty, Tarjetas.BLANCO);
			centrado(p, "fina_12", "Empieza en " + segundos(ahora), medio, ty + 16, Tarjetas.CLARO);
		} else {
			centrado(p, "gruesa_13", que.opciones().get(urna.get(Math.floorMod(que.sale() + centro - VUELTAS, n))).nombre(), medio, ty + 4, Tarjetas.SUAVE);
		}
	}

	private static void centrado(Pintor p, String letra, String texto, float medio, float base, int color) {
		p.texto(letra, texto, medio - p.mide(letra, texto) / 2F, base, color);
	}

	/** De 0 a 1, pasándose un poco antes de asentarse. */
	private static float salto(float k) {
		k = Math.clamp(k, 0, 1) - 1;
		return 1 + 2.7F * k * k * k + 1.7F * k * k;
	}

	private static int con(int color, float alfa) {
		return Math.round(255 * alfa) << 24 | color & 0xFFFFFF;
	}
}
