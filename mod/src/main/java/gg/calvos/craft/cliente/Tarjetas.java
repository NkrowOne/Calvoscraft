package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.mixin.ToastManagerAccessor;
import gg.calvos.craft.red.AvisoPayload;
import gg.calvos.craft.red.PeticionPayload;
import gg.calvos.craft.red.RespuestaPayload;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * La invitación a un juego y los avisos del concurso llegan a todos, así que salen pequeños y callan: la primera pulsación la amplía y la segunda acepta.
 * Lo que se puede aceptar o rechazar (juego/Peticiones), en la esquina superior derecha y sin quitar el ratón. Aceptar y rechazar contestan a la primera; las demás esperan debajo, resumidas, y cada una enseña su propia tecla.
 * Lo que solo informa (un lugar descubierto) es una placa dorada, más pequeña, a la izquierda de esa columna, que es también la de los logros de Minecraft: se apilan y se retiran solas.
 */
final class Tarjetas {
	private static final KeyMapping ACEPTAR = new KeyMapping("key.calvoscraft.aceptar", InputConstants.KEY_F6, CalvosCraftCliente.TECLAS);
	private static final KeyMapping RECHAZAR = new KeyMapping("key.calvoscraft.rechazar", InputConstants.KEY_F8, CalvosCraftCliente.TECLAS);
	/** Cuando se acumulan, cada cosa que se puede aceptar tiene su tecla: la primera, la de aceptar; las dos siguientes, estas. */
	private static final KeyMapping SEGUNDA = new KeyMapping("key.calvoscraft.aceptar_2", InputConstants.KEY_F9, CalvosCraftCliente.TECLAS);
	private static final KeyMapping TERCERA = new KeyMapping("key.calvoscraft.aceptar_3", InputConstants.KEY_F10, CalvosCraftCliente.TECLAS);
	private static final KeyMapping[] TECLAS = {ACEPTAR, SEGUNDA, TERCERA};
	private static final int ANCHO = 276, MARGEN = 10, CABECERA = 27, BOTON = 28, RESUMIDA = 36, HUECO = 6;
	/** Las que se ven debajo de la primera. */
	private static final int DEBAJO = 2;
	/** La pequeña, y lo que tarda en ampliarse. */
	private static final int CHICA = 38, CHICA_ANCHO = 240, CRECE = 170;
	/** Las que salen pequeñas. La del concurso solo informa: su primera frase se lee sin ampliarla y no lleva cuenta atrás. */
	private static final String JUEGOS = "juegos", CONCURSO = "concurso";
	/** La de quien ya se ha apuntado a un juego: se queda hasta que empieza. */
	private static final String APUNTADO = "apuntado";
	private static final int VERDE = 0xFF7CEBA0;
	private static final int ENTRA = 220, SALE = 260;
	/** Lo que tarda en poder contestarse la que pasa a ser la primera: la tecla podía ser para la anterior. */
	private static final int PAUSA = 400;
	private static final int PANEL = 0xF5131D38, PANEL2 = 0xF50F172D, AZUL = 0xFF2B5C9E, AZUL2 = 0xFF1C3F75, CARTA = 0xFF1C2947, HUNDIDA = 0xFF17223D;
	private static final int LINEA = 0xFF2B3C66, BLANCO = 0xFFFFFFFF, SUAVE = 0xFFB4C1DC, CLARO = 0xFFC9DBF5;
	/** Las placas doradas: su ancho, cuántas se ven a la vez y sus colores. */
	private static final int PLACA = 236, VISIBLES = 3;
	private static final int ORO = 0xF8F8D06A, ORO2 = 0xF8E5A630, BRILLO = 0x66FFF3C4, TINTA = 0xFF2B1B04, TINTA2 = 0xFF553A0A, TINTA3 = 0xFF7A5510, CHAPA = 0xFF3B2807, CHAPA2 = 0xFF8A651C, CREMA = 0xFFFFEEC2;
	/** Lo que ocupan, en puntos de la interfaz, un logro de Minecraft, la barra de arriba y el mapa pequeño. */
	private static final int LOGRO = 160, ALTO_LOGRO = 32, BARRA = 24, MAPA = 108;

	private static final class Tarjeta {
		PeticionPayload que;
		long llega, acaba;
		/** Cuándo ha pasado a ser la primera, y cuándo ha empezado a irse. */
		long primera, seVa;
		/** Lo contestado, mientras se va. */
		Boolean acepta;
		/** Cuándo se ha ampliado, si era de las pequeñas. */
		long abre;
		float y = Float.NaN;
		/** La tecla que la acepta, o null si le toca esperar. */
		KeyMapping tecla;

		boolean discreta() {
			return this.que.id().equals(JUEGOS) || this.que.id().equals(APUNTADO) || this.informa();
		}

		boolean informa() {
			return this.que.id().equals(CONCURSO);
		}

		boolean chica() {
			return this.discreta() && this.abre == 0;
		}
	}

	private static final class Aviso {
		AvisoPayload que;
		/** Cuándo ha empezado a verse: hasta entonces espera su turno y no gasta su tiempo. */
		long llega, acaba, seVa;
		float y = Float.NaN;
		KeyMapping tecla;
		boolean hecho;
	}

	private static final List<Tarjeta> TODAS = new ArrayList<>();
	private static final List<Aviso> AVISOS = new ArrayList<>();
	/** A quién contesta cada tecla y desde cuándo: la que acaba de cambiar de dueño no contesta enseguida, porque la pulsación podía ser para el anterior. */
	private static final Object[] DUENOS = new Object[TECLAS.length];
	private static final long[] DESDE = new long[TECLAS.length];
	/** La última pequeña que se ha aceptado: si vuelve pidiendo otra cosa, vuelve ampliada. */
	private static Tarjeta ultima;

	private Tarjetas() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(PeticionPayload.TYPE, PeticionPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RespuestaPayload.TYPE, RespuestaPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(AvisoPayload.TYPE, AvisoPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(PeticionPayload.TYPE, (que, contexto) -> recibir(que));
		ClientPlayNetworking.registerGlobalReceiver(AvisoPayload.TYPE, (que, contexto) -> recibir(que));
		KeyMappingHelper.registerKeyMapping(ACEPTAR);
		KeyMappingHelper.registerKeyMapping(RECHAZAR);
		KeyMappingHelper.registerKeyMapping(SEGUNDA);
		KeyMappingHelper.registerKeyMapping(TERCERA);
		ClientTickEvents.END_CLIENT_TICK.register(Tarjetas::tic);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "tarjetas"), Tarjetas::dibujar);
	}

	static void vaciar() {
		TODAS.clear();
		AVISOS.clear();
	}

	private static void recibir(AvisoPayload que) {
		Aviso a = AVISOS.stream().filter(x -> x.seVa == 0 && x.que.id().equals(que.id())).findFirst().orElse(null);
		if (que.quedan() <= 0) {
			if (a != null) {
				a.seVa = Util.getMillis();
			}
			return;
		}
		if (!que.accion().isEmpty()) { // De varios seguidos de la misma serie, solo el último ofrece su tecla: todas harían lo mismo.
			for (Aviso x : AVISOS) {
				if (x.que.serie().equals(que.serie())) {
					x.que = new AvisoPayload(x.que.id(), x.que.figura(), x.que.apartado(), x.que.titulo(), x.que.premio(), x.que.detalle(), "", x.que.quedan());
				}
			}
		}
		if (a == null) {
			AVISOS.add(a = new Aviso());
		}
		a.que = que;
		a.acaba = a.llega == 0 ? 0 : Util.getMillis() + que.quedan() * 50L;
	}

	private static void recibir(PeticionPayload que) {
		long ahora = Util.getMillis();
		Tarjeta t = TODAS.stream().filter(x -> x.seVa == 0 && x.que.id().equals(que.id())).findFirst().orElse(null);
		if (que.quedan() <= 0) {
			if (t != null) {
				t.seVa = ahora;
			}
			return;
		}
		if (t == null) {
			t = new Tarjeta();
			t.llega = ahora;
			t.que = que;
			if (t.discreta()) {
				if (que.id().equals(JUEGOS) && ultima != null && ahora - ultima.seVa < 3000 && !ultima.que.aceptar().equals(que.aceptar())) {
					t.abre = ahora - CRECE;
				}
				TODAS.add(t);
			} else { // Lo que pide una persona va antes que lo que se anuncia a todos.
				int i = 0;
				while (i < TODAS.size() && !TODAS.get(i).discreta()) {
					i++;
				}
				TODAS.add(i, t);
			}
		} else if (!t.que.detalle().equals(que.detalle())) {
			t.primera = 0; // Ahora pide otra cosa: la pausa empieza de nuevo.
		}
		t.que = que;
		t.acaba = ahora + que.quedan() * 50L;
	}

	private static void tic(Minecraft mc) {
		long ahora = Util.getMillis();
		TODAS.removeIf(t -> t.seVa != 0 && ahora - t.seVa > SALE);
		Tarjeta primera = null;
		for (Tarjeta t : TODAS) {
			if (t.seVa == 0 && ahora >= t.acaba) {
				t.seVa = ahora;
			}
			if (t.seVa == 0 && primera == null) {
				primera = t;
				t.primera = t.primera == 0 ? ahora : t.primera;
			} else if (t.seVa == 0) {
				t.primera = 0;
			}
		}
		AVISOS.removeIf(a -> a.seVa != 0 && ahora - a.seVa > SALE);
		int vistos = 0;
		for (Aviso a : AVISOS) {
			if (a.seVa != 0 || vistos == VISIBLES) {
				continue;
			}
			if (a.llega == 0) {
				a.llega = ahora;
				a.acaba = ahora + a.que.quedan() * 50L;
			}
			if (ahora >= a.acaba) {
				a.seVa = ahora;
			} else {
				vistos++;
			}
		}
		repartir(ahora);
		boolean depurando = InputConstants.isKeyDown(InputConstants.KEY_F3); // F3 y F6 juntas son de Minecraft.
		boolean si = pulsada(ACEPTAR), no = pulsada(RECHAZAR);
		boolean[] otras = {false, pulsada(SEGUNDA), pulsada(TERCERA)};
		if (depurando) {
			return;
		}
		for (int i = 1; i < TECLAS.length; i++) {
			if (otras[i] && ahora - DESDE[i] >= PAUSA) {
				if (DUENOS[i] instanceof Aviso a) {
					hacer(mc, a, ahora);
				} else if (DUENOS[i] instanceof Tarjeta t) {
					deDebajo(mc, t, ahora);
				}
				return;
			}
		}
		if (primera == null && si != no && DUENOS[0] instanceof Aviso a && ahora - DESDE[0] >= PAUSA) { // Sin peticiones, la primera placa: aceptar hace lo que ofrece y rechazar la retira.
			if (si) {
				hacer(mc, a, ahora);
			} else {
				a.seVa = ahora;
			}
			return;
		}
		if (primera == null || si == no || ahora - primera.primera < PAUSA) {
			return;
		}
		if (si && primera.chica()) {
			primera.abre = ahora;
			primera.primera = ahora - PAUSA / 2;
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
			return;
		}
		contestar(mc, primera, si, ahora);
	}

	/** Cada cosa que se puede aceptar, con su tecla: la primera tarjeta, las que esperan debajo y las placas que ofrecen algo. */
	private static void repartir(long ahora) {
		List<Object> orden = new ArrayList<>();
		int debajo = 0;
		for (Tarjeta t : TODAS) {
			if (t.seVa == 0) {
				t.tecla = null;
				if (orden.isEmpty() || debajo++ < DEBAJO) {
					orden.add(t);
				}
			}
		}
		int vistos = 0;
		for (Aviso a : AVISOS) {
			if (a.seVa == 0 && a.llega != 0 && vistos++ < VISIBLES) {
				a.tecla = null;
				if (!a.que.accion().isEmpty()) {
					orden.add(a);
				}
			}
		}
		for (int i = 0; i < TECLAS.length; i++) {
			Object de = i < orden.size() ? orden.get(i) : null;
			if (de != DUENOS[i]) {
				DUENOS[i] = de;
				DESDE[i] = ahora;
			}
			if (de instanceof Tarjeta t) {
				t.tecla = TECLAS[i];
			} else if (de instanceof Aviso a) {
				a.tecla = TECLAS[i];
			}
		}
	}

	private static void contestar(Minecraft mc, Tarjeta t, boolean si, long ahora) {
		ultima = t;
		t.acepta = si;
		t.seVa = ahora;
		if (ClientPlayNetworking.canSend(RespuestaPayload.TYPE)) {
			ClientPlayNetworking.send(new RespuestaPayload(t.que.id(), si));
		}
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, si ? 1.2F : 0.8F));
	}

	/** La tecla de una que espera debajo: la pequeña pasa a ser la primera y se amplía, para leerla antes de aceptar; la de una persona, que ya se lee entera, se acepta. */
	private static void deDebajo(Minecraft mc, Tarjeta t, long ahora) {
		if (!t.discreta()) {
			contestar(mc, t, true, ahora);
			return;
		}
		TODAS.remove(t);
		TODAS.addFirst(t);
		t.abre = ahora;
		t.y = Float.NaN;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
	}

	private static void hacer(Minecraft mc, Aviso a, long ahora) {
		a.hecho = true;
		a.seVa = ahora;
		if (ClientPlayNetworking.canSend(RespuestaPayload.TYPE)) {
			ClientPlayNetworking.send(new RespuestaPayload(a.que.id(), true));
		}
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2F));
	}

	private static boolean pulsada(KeyMapping tecla) {
		boolean si = false;
		while (tecla.consumeClick()) {
			si = true;
		}
		return si;
	}

	// ---- Dibujo ----

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		if (TODAS.isEmpty() && AVISOS.isEmpty() || Minecraft.getInstance().player == null) {
			return;
		}
		Pintor p = new Pintor(g);
		long ahora = Util.getMillis();
		float y = placas(p, reloj, ahora, arriba(p));
		boolean completa = true;
		int resumidas = 0, ocultas = 0;
		for (Tarjeta t : TODAS) {
			boolean seVa = t.seVa != 0;
			if (seVa && t.primera == 0) {
				continue; // Se retira una que esperaba: no hay nada que despedir.
			}
			if (!seVa && !completa && resumidas == DEBAJO) {
				ocultas++;
				continue;
			}
			float entra = suave((ahora - t.llega) / (float) ENTRA), sale = seVa ? suave((ahora - t.seVa) / (float) SALE) : 0;
			// Las de debajo suben poco a poco cuando la primera se va.
			t.y = Float.isNaN(t.y) || Math.abs(t.y - y) < 0.5F ? y : t.y + (y - t.y) * Math.min(1, reloj.getRealtimeDeltaTicks() * 0.45F);
			float x = p.ancho - MARGEN - ANCHO + 26 * (1 - entra) + 26 * sale;
			p.alfa = entra * (1 - sale);
			float alto = t.discreta() && ahora - t.abre >= CRECE && t.abre != 0 && (seVa || completa) ? entera(p, t, x, t.y, ahora) : t.discreta() ? chica(p, t, x + ANCHO, t.y, ahora, completa || seVa) : seVa || completa ? entera(p, t, x, t.y, ahora) : resumida(p, t, x, t.y, ahora);
			if (seVa) {
				continue;
			}
			resumidas += completa ? 0 : 1;
			completa = false;
			y += alto + HUECO;
		}
		p.alfa = 1;
		if (ocultas > 0) {
			String mas = ocultas == 1 ? "Y otra petición más" : "Y " + ocultas + " peticiones más";
			int w = p.mide("gruesa_10", mas) + 18;
			p.caja(p.ancho - MARGEN - w, y, w, 19, 9.5F, PANEL);
			p.texto("gruesa_10", mas, p.ancho - MARGEN - w + 9, y + 13, SUAVE);
		}
		p.fin();
	}

	/** Lo que ocupa hacia cada lado el texto de la barra de arriba, en puntos de la interfaz. */
	private static final int TITULO = 155;

	/** Debajo de los iconos de los efectos: una fila para los buenos y otra para los malos. */
	private static float arriba(Pintor p) {
		int filas = 0;
		for (MobEffectInstance e : Minecraft.getInstance().player.getActiveEffects()) {
			if (e.showIcon()) {
				filas = Math.max(filas, e.getEffect().value().isBeneficial() ? 1 : 2);
			}
		}
		float efectos = filas == 0 ? 0 : 26 * filas / p.unidad();
		// Los logros de Minecraft salen en esta misma esquina: mientras haya alguno, las tarjetas empiezan debajo y no lo tapan.
		float logros = ((ToastManagerAccessor) Minecraft.getInstance().gui.toastManager()).calvoscraft$ocupados().length() * ALTO_LOGRO / p.unidad();
		// En una ventana estrecha, la tarjeta llega hasta el texto de la barra que hay arriba en el centro: se pone debajo.
		boolean estrecha = p.ancho / 2F - MARGEN - ANCHO < TITULO / p.unidad();
		return Math.max(MARGEN + Math.max(efectos, estrecha ? 18 / p.unidad() : 0), logros == 0 ? 0 : logros + HUECO);
	}

	private static float suave(float k) {
		k = Math.clamp(k, 0, 1);
		return 1 - (1 - k) * (1 - k);
	}

	private static String segundos(Tarjeta t, long ahora) {
		return Math.max(0, (t.acaba - ahora + 999) / 1000) + " s";
	}

	private static float entera(Pintor p, Tarjeta t, float x, float y, long ahora) {
		List<String> detalle = partir(p, t.que.detalle(), ANCHO - 72);
		float cuerpo = cuerpo(detalle), alto = alto(p, t);
		p.caja(x - 1, y + 3, ANCHO + 2, alto + 1, 13, 0x55000000);
		p.caja(x, y, ANCHO, alto, 12, PANEL, PANEL2, false);
		p.caja(x, y, ANCHO, CABECERA, 12, AZUL, AZUL2, true);
		p.caja(x, y + CABECERA - 13, ANCHO, 13, 0, AZUL, AZUL2, true);
		String s = t.informa() ? "" : segundos(t, ahora);
		int ws = p.mide("gruesa_13", s);
		p.texto("gruesa_10", p.recortar("gruesa_10", t.que.apartado(), ANCHO - 40 - ws), x + 14, y + 17.5F, CLARO);
		p.texto("gruesa_13", s, x + ANCHO - 14 - ws, y + 18.5F, BLANCO);
		p.caja(x, y + CABECERA, ANCHO, 3, 0, 0xFF0A1022);
		p.caja(x, y + CABECERA, ANCHO * Math.clamp((t.acaba - ahora) / (t.que.total() * 50F), 0, 1), 3, 0, 0xFFFFE08A, 0xFFFFC94A, true);

		float cy = y + CABECERA + 3 + 10;
		retrato(p, t.que, x + 12, cy + (cuerpo - 44) / 2, 44, PANEL);
		float ty = cy + (cuerpo - 15 * detalle.size() - 14) / 2 + 12;
		p.texto("gruesa_15", p.recortar("gruesa_15", t.que.titulo(), ANCHO - 72), x + 64, ty, BLANCO);
		for (String l : detalle) {
			p.texto("fina_12", l, x + 64, ty += 15, SUAVE);
		}

		float by = cy + cuerpo + 8, medio = (ANCHO - 24 - 8) / 2F;
		boton(p, ACEPTAR, t.que.aceptar(), x + 12, by, medio, true, t.acepta != null && t.acepta);
		boton(p, RECHAZAR, t.que.rechazar(), x + 12 + medio + 8, by, medio, false, t.acepta != null && !t.acepta);
		return alto;
	}

	/** La que se anuncia a todos: el dibujo del juego, su nombre y la tecla para saber más. Al ampliarse, crece hasta la forma de las demás. */
	private static float chica(Pintor p, Tarjeta t, float derecha, float y, long ahora, boolean primera) {
		float k = t.abre == 0 || !primera ? 0 : suave((ahora - t.abre) / (float) CRECE);
		float ancho = t.informa() ? ANCHO : CHICA_ANCHO, w = ancho + (ANCHO - ancho) * k, h = CHICA + (alto(p, t) - CHICA) * k, x = derecha - w, alfa = p.alfa;
		p.caja(x - 1, y + 2, w + 2, h + 1, 12, 0x44000000);
		p.caja(x, y, w, h, 12, PANEL, PANEL2, false);
		p.alfa = alfa * (1 - k);
		retrato(p, t.que, x + 7, y + (CHICA - 28) / 2F, 28, PANEL);
		float fin = x + w - 10;
		if (t.tecla != null) {
			fin -= tecla(p, t.tecla, fin, y + 11, HUNDIDA, 0xFF4A5F92, BLANCO) + 8;
		}
		float cabe = fin - x - 43;
		p.texto("gruesa_13", p.recortar("gruesa_13", t.que.titulo(), cabe), x + 43, y + 17, BLANCO);
		if (t.informa()) {
			p.texto("fina_10", p.recortar("fina_10", t.que.detalle().split("\\. ")[0].replaceFirst("\\.$", ""), cabe), x + 43, y + 29, SUAVE);
		} else {
			// Tras el punto de la cabecera va cuántos se han apuntado.
			int corte = t.que.apartado().indexOf(" · ");
			String van = corte < 0 ? "" : t.que.apartado().substring(corte), antes = t.que.id().equals(APUNTADO) ? "Apuntado" : "";
			float tx = x + 43;
			if (!antes.isEmpty()) {
				p.texto("gruesa_10", antes, tx, y + 29, VERDE);
				tx += p.mide("gruesa_10", antes);
			}
			boolean solo = van.endsWith(" 1 apuntado");
			String resto = antes.isEmpty() ? "Empieza en " + segundos(t, ahora) + van : solo ? " · Empieza en " + segundos(t, ahora) : " · " + segundos(t, ahora) + van;
			p.texto("fina_10", p.recortar("fina_10", resto, cabe - (tx - x - 43)), tx, y + 29, SUAVE);
		}
		p.alfa = alfa;
		return h;
	}

	private static float alto(Pintor p, Tarjeta t) {
		return CABECERA + 3 + 10 + cuerpo(partir(p, t.que.detalle(), ANCHO - 72)) + 8 + BOTON + 10;
	}

	private static float cuerpo(List<String> detalle) {
		return Math.max(48, 20 + 15 * detalle.size());
	}

	private static float resumida(Pintor p, Tarjeta t, float x, float y, long ahora) {
		p.caja(x - 1, y + 2, ANCHO + 2, RESUMIDA + 1, 11, 0x44000000);
		p.caja(x, y, ANCHO, RESUMIDA, 10, PANEL, PANEL2, false);
		retrato(p, t.que, x + 9, y + (RESUMIDA - 22) / 2F, 22, PANEL);
		String s = segundos(t, ahora);
		int ws = p.mide("gruesa_10", s);
		p.texto("gruesa_10", s, x + ANCHO - 12 - ws, y + RESUMIDA / 2F + 3.5F, CLARO);
		float cabe = ANCHO - 40 - 24 - ws;
		if (t.tecla != null) { // La que espera también se puede aceptar, con su propia tecla.
			cabe -= tecla(p, t.tecla, x + ANCHO - 20 - ws, y + (RESUMIDA - 16) / 2F, HUNDIDA, 0xFF4A5F92, BLANCO) + 8;
		}
		p.texto("gruesa_10", p.recortar("gruesa_10", t.que.titulo(), cabe), x + 40, y + 16, BLANCO);
		p.texto("fina_10", p.recortar("fina_10", t.que.detalle(), cabe), x + 40, y + 28, SUAVE);
		return RESUMIDA;
	}

	/** El nombre de una tecla en su recuadro, que acaba en ese punto. @return lo que ocupa */
	private static float tecla(Pintor p, KeyMapping cual, float fin, float y, int fondo, int borde, int color) {
		String tecla = p.recortar("gruesa_10", cual.getTranslatedKeyMessage().getString(), 50);
		int w = p.mide("gruesa_10", tecla) + 12;
		p.caja(fin - w, y, w, 16, 4, fondo);
		p.borde(fin - w, y, w, 16, 4, 1, borde);
		p.texto("gruesa_10", tecla, fin - w + 6, y + 11.5F, color);
		return w;
	}

	// ---- Las placas doradas ----

	/**
	 * A la izquierda de la columna de las tarjetas y de los logros, bajo la barra de arriba. Si la ventana es tan estrecha que taparían el mapa pequeño, van en la columna, encima de las tarjetas.
	 *
	 * @return dónde empiezan las tarjetas
	 */
	private static float placas(Pintor p, DeltaTracker reloj, long ahora, float arriba) {
		if (AVISOS.isEmpty()) {
			return arriba;
		}
		float derecha = p.ancho - MARGEN - Math.max(ANCHO, LOGRO / p.unidad()) - HUECO * 2, y = Math.max(MARGEN, BARRA / p.unidad());
		boolean aparte = derecha - PLACA > MAPA / p.unidad();
		if (!aparte) {
			derecha = p.ancho - MARGEN;
			y = arriba;
		}
		int vistos = 0, esperan = 0;
		for (Aviso a : AVISOS) {
			boolean seVa = a.seVa != 0;
			if (a.llega == 0 || !seVa && vistos == VISIBLES) {
				esperan += seVa ? 0 : 1;
				continue;
			}
			float entra = suave((ahora - a.llega) / (float) ENTRA), sale = seVa ? suave((ahora - a.seVa) / (float) SALE) : 0;
			a.y = Float.isNaN(a.y) || Math.abs(a.y - y) < 0.5F ? y : a.y + (y - a.y) * Math.min(1, reloj.getRealtimeDeltaTicks() * 0.45F);
			p.alfa = entra * (1 - sale);
			float alto = placa(p, a, derecha - PLACA + 20 * (1 - entra), a.y - 10 * sale, ahora);
			if (!seVa) {
				vistos++;
				y += alto + HUECO;
			}
		}
		p.alfa = 1;
		if (esperan > 0) {
			String mas = esperan == 1 ? "Y otro aviso más" : "Y " + esperan + " avisos más";
			int w = p.mide("gruesa_10", mas) + 18;
			p.caja(derecha - w, y, w, 19, 9.5F, ORO2);
			p.texto("gruesa_10", mas, derecha - w + 9, y + 13, TINTA);
			y += 19 + HUECO;
		}
		return aparte ? arriba : y;
	}

	private static float placa(Pintor p, Aviso a, float x, float y, long ahora) {
		List<String> detalle = a.que.detalle().isEmpty() ? List.of() : partir(p, "fina_10", a.que.detalle(), PLACA - 58, 2);
		boolean ofrece = !a.que.accion().isEmpty();
		float alto = 42 + 12 * detalle.size() + (ofrece ? 22 : 0);
		p.caja(x - 1, y + 2, PLACA + 2, alto + 1, 12, 0x44000000);
		p.caja(x, y, PLACA, alto, 11, ORO, ORO2, false);
		p.borde(x, y, PLACA, alto, 11, 1, BRILLO);
		p.figura(a.que.figura(), x + 8, y + 7, 32);
		int wp = p.mide("gruesa_10", a.que.premio());
		p.texto("gruesa_10", p.recortar("gruesa_10", a.que.apartado(), PLACA - 58), x + 46, y + 17, TINTA3);
		p.texto("gruesa_10", a.que.premio(), x + PLACA - 12 - wp, y + 32.5F, TINTA);
		p.texto("gruesa_15", p.recortar("gruesa_15", a.que.titulo(), PLACA - 58 - wp - 8), x + 46, y + 33, TINTA);
		float ty = y + 33;
		for (String l : detalle) {
			p.texto("fina_10", l, x + 46, ty += 12, TINTA2);
		}
		if (ofrece) {
			float by = y + alto - 25;
			float wt = a.tecla == null ? 0 : tecla(p, a.tecla, x + 46 + p.mide("gruesa_10", p.recortar("gruesa_10", a.tecla.getTranslatedKeyMessage().getString(), 50)) + 12, by, a.hecho ? CHAPA2 : CHAPA, CHAPA2, CREMA) + 7;
			p.texto("gruesa_10", p.recortar("gruesa_10", a.que.accion(), PLACA - 58 - wt), x + 46 + wt, by + 11.5F, TINTA);
		}
		return alto;
	}

	private static void retrato(Pintor p, PeticionPayload que, float x, float y, int lado, int fondo) {
		if (que.cara() == null) {
			p.figura(que.figura(), x - lado * 0.08F, y - lado * 0.08F, Math.round(lado * 1.16F));
			return;
		}
		var conexion = Minecraft.getInstance().getConnection();
		var quien = conexion == null ? null : conexion.getPlayerInfo(que.cara());
		int cara = lado > 30 ? 40 : lado;
		p.cara((quien != null ? quien.getSkin() : DefaultPlayerSkin.get(que.cara())).body().texturePath(), quien == null || quien.showHat(), x + (lado - cara) / 2F, y + (lado - cara) / 2F, cara, 6, fondo);
	}

	private static void boton(Pintor p, KeyMapping cual, String texto, float x, float y, float w, boolean principal, boolean elegido) {
		if (principal) {
			p.caja(x, y, w, BOTON, 8, elegido ? 0xFF4C8AD8 : AZUL, elegido ? 0xFF3A72BE : 0xFF244E89, false);
		} else {
			p.caja(x, y, w, BOTON, 8, elegido ? 0xFF33497A : CARTA);
			p.borde(x, y, w, BOTON, 8, 1, LINEA);
		}
		String tecla = p.recortar("gruesa_10", cual.getTranslatedKeyMessage().getString(), w / 2 - 14);
		int wt = p.mide("gruesa_10", tecla) + 12;
		p.caja(x + 6, y + 6, wt, BOTON - 12, 4, principal ? 0xFF122B54 : HUNDIDA);
		p.borde(x + 6, y + 6, wt, BOTON - 12, 4, 1, principal ? 0xFF7FB0E6 : 0xFF4A5F92);
		p.texto("gruesa_10", tecla, x + 12, y + BOTON / 2F + 3.5F, BLANCO);
		String t = p.recortar("gruesa_10", texto, w - wt - 18);
		p.texto("gruesa_10", t, x + 6 + wt + (w - wt - 6 - p.mide("gruesa_10", t)) / 2, y + BOTON / 2F + 3.5F, principal ? BLANCO : CLARO);
	}

	/** En cuatro líneas como mucho. */
	private static List<String> partir(Pintor p, String texto, float cabe) {
		return partir(p, "fina_12", texto, cabe, 4);
	}

	private static List<String> partir(Pintor p, String letra, String texto, float cabe, int lineas) {
		List<String> l = new ArrayList<>();
		String linea = "";
		for (String palabra : texto.split(" ")) {
			String con = linea.isEmpty() ? palabra : linea + " " + palabra;
			if (l.size() < lineas - 1 && !linea.isEmpty() && p.mide(letra, con) > cabe) {
				l.add(linea);
				con = palabra;
			}
			linea = con;
		}
		l.add(p.recortar(letra, linea, cabe));
		return l;
	}
}
