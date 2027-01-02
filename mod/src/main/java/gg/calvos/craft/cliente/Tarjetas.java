package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.mixin.ToastManagerAccessor;
import gg.calvos.craft.red.AvisoPayload;
import gg.calvos.craft.red.ParticipantesPayload;
import gg.calvos.craft.red.PeticionPayload;
import gg.calvos.craft.red.RespuestaPayload;
import gg.calvos.craft.red.VotacionPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;

/**
 * La votación de un juego, la invitación a un evento y los avisos del concurso llegan a todos, así que salen pequeños y callan: la primera pulsación la amplía y la segunda acepta.
 * Lo que se puede aceptar o rechazar (juego/Peticiones), en la esquina superior derecha y sin quitar el ratón. Aceptar y rechazar contestan a la primera; las demás esperan debajo, resumidas, y cada una enseña su propia tecla.
 * Lo que solo informa (un lugar descubierto) es una tarjeta dorada y sin teclas, con la misma columna, ancho y apilado. Va debajo de las que se contestan, la última en llegar delante, y se retira sola.
 * Quien espera a alguien que está a punto de teletransportarse ve cómo va (juego/Viajes): la petición que ha aceptado se convierte en esa tarjeta, azul durante la cuenta, verde al llegar y roja si se cancela. Solo se contesta si se puede repetir la petición.
 * Los logros de Minecraft, en lugar de su aviso de serie, son una tarjeta siempre pequeña al final de la columna.
 */
public final class Tarjetas {
	static final KeyMapping ACEPTAR = new KeyMapping("key.calvoscraft.aceptar", InputConstants.KEY_F6, CalvosCraftCliente.TECLAS);
	static final KeyMapping RECHAZAR = new KeyMapping("key.calvoscraft.rechazar", InputConstants.KEY_F8, CalvosCraftCliente.TECLAS);
	/** Cuando se acumulan, cada cosa que se puede aceptar tiene su tecla: la primera, la de aceptar; las dos siguientes, estas. */
	private static final KeyMapping SEGUNDA = new KeyMapping("key.calvoscraft.aceptar_2", InputConstants.KEY_F9, CalvosCraftCliente.TECLAS);
	private static final KeyMapping TERCERA = new KeyMapping("key.calvoscraft.aceptar_3", InputConstants.KEY_F10, CalvosCraftCliente.TECLAS);
	static final KeyMapping[] TECLAS = {ACEPTAR, SEGUNDA, TERCERA};
	static final int ANCHO = 276, MARGEN = 10, CABECERA = 27, BOTON = 28, RESUMIDA = 36, HUECO = 6;
	/** Las que se ven debajo de la primera. */
	private static final int DEBAJO = 2;
	/** La pequeña, y lo que tarda en ampliarse. */
	private static final int CHICA = 38, CRECE = 200;
	/** La de un amigo que se ha conectado, de una sola línea. */
	private static final int FINA = 24;
	/** Las que salen pequeñas. La del concurso solo informa: su primera frase se lee sin ampliarla y no lleva cuenta atrás. */
	private static final String JUEGOS = "juegos", CONCURSO = "concurso", VOTACION = "votacion";
	/** La de quien ya se ha apuntado a un juego: se queda hasta que empieza. */
	static final String APUNTADO = "apuntado";
	private static final int ENTRA = 220, SALE = 260;
	/** Lo que tarda en poder contestarse la que pasa a ser la primera: la tecla podía ser para la anterior. */
	private static final int PAUSA = 400;
	static final int PANEL = 0xF5131D38, PANEL2 = 0xF50F172D, AZUL = 0xFF2B5C9E, AZUL2 = 0xFF1C3F75, CARTA = 0xFF1C2947, HUNDIDA = 0xFF17223D;
	static final int LINEA = 0xFF2B3C66, BLANCO = 0xFFFFFFFF, SUAVE = 0xFFB4C1DC, CLARO = 0xFFC9DBF5;
	/** Las que solo informan: el fondo y sus letras, de más a menos oscuras. */
	private static final int ORO = 0xF8F8D06A, ORO2 = 0xF8E5A630, BRILLO = 0x66FFF3C4, TINTA = 0xFF2B1B04, TINTA2 = 0xFF553A0A, TINTA3 = 0xFF7A5510;
	/** La de un viaje, y la petición de la que sale: detrás llevan de quién son. Cómo va lo dice su figura, que no usa porque lleva una cara. */
	private static final String IDA = "ida:", PIDE = "viaje:", VA = "va", LLEGA = "llega";
	/** Las dos puntas de la banda, las de su barra y la letra. */
	private static final int[] AZULES = {AZUL, AZUL2, 0xFFFFE08A, 0xFFFFC94A, CLARO}, VERDES = {0xFF2C8757, 0xFF1A5C3E, 0xFF7CEBA0, 0xFF7CEBA0, 0xFFDCF7E7}, ROJOS = {0xFFA63D48, 0xFF74232F, 0xFFFF9C92, 0xFFFF9C92, 0xFFFFE0DC};
	/** Lo que brilla el borde al cambiar, lo que se queda una petición de viaje aceptada hasta que se convierte en esta, y lo que espera esta a saber si ha llegado. */
	private static final int BRILLA = 900, CONVIERTE = 300, RETRASO = 1500;
	/** Lo que está a la vista un logro, en tics, y lo que le queda al cerrar un inventario, en milisegundos. */
	private static final int LOGRO = 5 * 20, AL_CERRAR = 2000;
	/** Lo que mide de alto un aviso de Minecraft, en puntos de la interfaz. */
	private static final int ALTO_AVISO = 32;

	static final class Tarjeta {
		PeticionPayload que;
		long llega, acaba;
		/** Cuándo ha pasado a ser la primera, y cuándo ha empezado a irse. */
		long primera, seVa;
		/** Lo contestado, mientras se va. */
		Boolean acepta;
		/** Cuándo se ha ampliado, si era de las pequeñas, y cuándo se ha vuelto a encoger. */
		long abre, cierra;
		float y = Float.NaN;
		/** Si sustituye a otra: no entra desde el lado. */
		boolean enSuSitio;
		/** La tecla que la acepta, o null si le toca esperar. */
		KeyMapping tecla;
		/** Lo que se gana, si solo informa; si es una petición, null. */
		String premio;
		/** Si se ha dibujado entera, para que se retire con la misma forma. */
		boolean entera;

		/** El dibujo, si es un logro de Minecraft; si no, null. */
		ItemStack logro;

		/** Lo que medía de alto la última vez, lo que medía al cambiar de forma y cuándo ha sido. */
		float alto, antes;
		long cambia;

		boolean aviso() {
			return this.premio != null;
		}

		/** Un amigo que se ha conectado. */
		boolean fina() {
			return this.que.id().startsWith(AvisoPayload.AMIGO);
		}

		/** Las que van al final de la columna, para no resumir a las demás. */
		boolean alFinal() {
			return this.logro != null || this.fina();
		}

		/** La de quien espera a alguien que se teletransporta. */
		boolean viaje() {
			return this.que.id().startsWith(IDA);
		}

		boolean va() {
			return this.viaje() && this.que.figura().equals(VA);
		}

		/** Si se acepta o se rechaza, y por eso lleva teclas. */
		boolean contesta() {
			return !this.aviso() && !(this.viaje() && this.que.aceptar().isEmpty());
		}

		/** La invitación a un juego o la de quien ya participa (TarjetaJuego). */
		boolean juego() {
			return this.que.id().equals(JUEGOS) || this.que.id().equals(APUNTADO);
		}

		/** La votación del próximo juego (TarjetaVotacion). */
		boolean voto() {
			return this.que.id().equals(VOTACION);
		}

		/** Cuánto está ampliada, de 0 a 1. */
		float ampliada(long ahora) {
			return this.abre != 0 ? suave((ahora - this.abre) / (float) CRECE) : this.cierra != 0 ? 1 - suave((ahora - this.cierra) / (float) CRECE) : 0;
		}

		boolean discreta() {
			return this.juego() || this.voto() || this.informa();
		}

		boolean informa() {
			return this.que.id().equals(CONCURSO);
		}

		boolean chica() {
			return this.discreta() && this.abre == 0;
		}
	}

	private static final List<Tarjeta> TODAS = new ArrayList<>();
	/** A quién contesta cada tecla y desde cuándo: la que acaba de cambiar de dueño no contesta enseguida, porque la pulsación podía ser para el anterior. */
	private static final Tarjeta[] DUENOS = new Tarjeta[TECLAS.length];
	private static final long[] DESDE = new long[TECLAS.length];
	/** Lo que paga cada logro: el servidor lo dice justo antes de que llegue. */
	private static final Map<String, String> PREMIOS = new HashMap<>();
	/** La última pequeña que se ha aceptado: si vuelve pidiendo otra cosa, vuelve ampliada. */
	private static Tarjeta ultima;

	private Tarjetas() {
	}

	static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(PeticionPayload.TYPE, PeticionPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RespuestaPayload.TYPE, RespuestaPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(AvisoPayload.TYPE, AvisoPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ParticipantesPayload.TYPE, ParticipantesPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(VotacionPayload.TYPE, VotacionPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(VotacionPayload.TYPE, (que, contexto) -> recibir(que));
		ClientPlayNetworking.registerGlobalReceiver(ParticipantesPayload.TYPE, (que, contexto) -> TarjetaJuego.recibir(que));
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
		PREMIOS.clear();
		TarjetaJuego.vaciar();
	}

	static boolean vacia() {
		return TODAS.isEmpty();
	}

	/** Si está apuntado a un juego. */
	static boolean participa() {
		return TODAS.stream().anyMatch(t -> t.que.id().equals(APUNTADO) && t.seVa == 0);
	}

	/** Un logro de Minecraft, en lugar de su aviso (mixin/ToastManagerMixin). @return si se enseña aquí */
	public static boolean logro(AdvancementHolder cual) {
		var ficha = cual.value().display().orElse(null);
		if (ficha == null) {
			return false;
		}
		String premio = PREMIOS.remove(AvisoPayload.LOGRO + cual.id()), tipo = switch (ficha.type()) {
			case TASK -> "Progreso conseguido";
			case GOAL -> "Objetivo conseguido";
			case CHALLENGE -> "Desafío superado";
		};
		recibir(new PeticionPayload(AvisoPayload.LOGRO + cual.id(), "", null, tipo, ficha.title().getString(), "", "", "", LOGRO, LOGRO), premio == null ? "" : premio, ficha.icon().create());
		if (ficha.type() == AdvancementType.CHALLENGE) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1));
		}
		return true;
	}

	private static void recibir(AvisoPayload que) {
		if (que.id().startsWith(AvisoPayload.LOGRO)) {
			PREMIOS.put(que.id(), que.premio());
			return;
		}
		recibir(new PeticionPayload(que.id(), que.figura(), que.fina() && !que.id().equals(AvisoPayload.AMIGO) ? UUID.fromString(que.id().substring(AvisoPayload.AMIGO.length())) : null, que.apartado(), que.titulo(), que.detalle(), "", "", que.quedan(), Math.max(1, que.quedan())), que.premio(), null);
	}

	private static void recibir(PeticionPayload que) {
		recibir(que, null, null);
	}

	/** La votación: quien ha dejado pasar la tarjeta no la vuelve a ver, aunque sigan llegando votos. */
	private static void recibir(VotacionPayload que) {
		long ahora = Util.getMillis();
		Tarjeta t = votacion();
		if (que.quedan() <= 0) {
			if (t != null) {
				t.seVa = ahora;
			}
			return;
		}
		if (t == null && !que.muestra()) {
			return;
		}
		TarjetaVotacion.recibir(que, ahora);
		recibir(new PeticionPayload(VOTACION, "juegos", null, "Juegos del Calvo", "Vota el próximo juego", "", "", "", que.quedan(), que.total()), null, null);
		t = votacion();
		t.acaba = TarjetaVotacion.acaba(t);
	}

	private static Tarjeta votacion() {
		return TODAS.stream().filter(x -> x.seVa == 0 && x.voto()).findFirst().orElse(null);
	}

	private static void recibir(PeticionPayload que, String premio, ItemStack logro) {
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
			t.premio = premio;
			t.logro = logro;
			if (t.aviso()) { // Detrás de todo lo que se contesta; los logros y los amigos, al final.
				int i = 0;
				while (i < TODAS.size() && (!TODAS.get(i).aviso() || t.alFinal() && !TODAS.get(i).alFinal())) {
					i++;
				}
				TODAS.add(i, t);
			} else if (t.discreta()) {
				if (que.id().equals(JUEGOS) && ultima != null && ahora - ultima.seVa < 3000 && !ultima.que.aceptar().equals(que.aceptar())) {
					t.abre = ahora - CRECE;
				}
				int i = 0;
				while (i < TODAS.size() && !TODAS.get(i).aviso()) {
					i++;
				}
				if (que.id().equals(APUNTADO)) { // La invitación se convierte en esta, en el mismo sitio.
					for (int k = 0; k < TODAS.size(); k++) {
						Tarjeta antes = TODAS.get(k);
						if (antes.que.id().equals(JUEGOS) || antes.voto()) {
							t.enSuSitio = true;
							t.y = antes.y;
							t.cierra = antes.abre == 0 || antes.voto() ? 0 : ahora;
							TODAS.remove(k);
							i = Math.min(k, TODAS.size());
							break;
						}
					}
				}
				TODAS.add(i, t);
			} else { // Lo que pide una persona va antes que lo que se anuncia a todos, y que un viaje en marcha.
				int i = 0;
				while (i < TODAS.size() && !TODAS.get(i).discreta() && !TODAS.get(i).aviso() && (!t.contesta() || TODAS.get(i).contesta())) {
					i++;
				}
				for (int k = 0; t.viaje() && k < TODAS.size(); k++) { // La petición aceptada se convierte en esta, en el mismo sitio.
					Tarjeta antes = TODAS.get(k);
					if (antes.que.id().equals(PIDE + que.id().substring(IDA.length()))) {
						t.enSuSitio = antes.primera != 0;
						t.y = antes.y;
						t.antes = antes.alto;
						t.cambia = ahora;
						TODAS.remove(k);
						i = Math.min(k, TODAS.size());
						break;
					}
				}
				TODAS.add(i, t);
			}
		} else if (!t.que.id().equals(APUNTADO) && !t.que.detalle().equals(que.detalle())) {
			t.primera = 0; // Ahora pide otra cosa: la pausa empieza de nuevo.
		}
		long acaba = ahora + que.quedan() * 50L;
		if (t.viaje() && !t.que.figura().equals(que.figura())) {
			t.antes = t.alto;
			t.cambia = ahora;
		} else if (t.va() && Math.abs(acaba - t.acaba) < CONVIERTE) { // Lo que tarda en llegar cada segundo no es siempre igual: la barra no da saltos.
			acaba = t.acaba;
		}
		t.que = que;
		t.acaba = acaba;
	}

	private static void tic(Minecraft mc) {
		long ahora = Util.getMillis();
		TODAS.removeIf(t -> t.seVa != 0 && ahora - t.seVa > SALE);
		if (votacion() instanceof Tarjeta voto) {
			TarjetaVotacion.tic(voto, ahora);
			voto.acaba = TarjetaVotacion.acaba(voto);
		}
		Tarjeta primera = null, encima = null;
		// Muchos logros se consiguen al fabricar algo: con el inventario abierto, la tarjeta espera a que se cierre.
		boolean inventario = mc.gui.screen() instanceof AbstractContainerScreen<?>;
		for (Tarjeta t : TODAS) {
			// Los sellos del pasaporte llegan a menudo con una ventana abierta, que las tapa.
			if (t.seVa == 0 && (inventario && t.logro != null || mc.gui.screen() != null && t.que.id().startsWith("sello:"))) {
				t.acaba = Math.max(t.acaba, ahora + AL_CERRAR);
			}
			if (t.seVa == 0 && ahora >= t.acaba + (t.va() ? RETRASO : 0)) {
				t.seVa = ahora;
			}
			if (!t.contesta()) {
				encima = primera == null && t.viaje() && t.seVa == 0 ? t : encima;
				t.primera = t.llega; // No se contesta, pero al irse se despide como la primera.
			} else if (t.seVa == 0 && primera == null) {
				primera = t;
				t.primera = t.primera == 0 ? ahora : t.primera;
			} else if (t.seVa == 0) {
				t.primera = 0;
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
				if (DUENOS[i] != null && DUENOS[i] == primera) {
					votar(mc, primera, i, ahora);
				} else if (DUENOS[i] != null) {
					deDebajo(mc, DUENOS[i], ahora);
				}
				return;
			}
		}
		if (primera == null || si == no || ahora - primera.primera < PAUSA) {
			return;
		}
		if (si && encima != null) { // Está debajo de un viaje en marcha, resumida.
			deDebajo(mc, primera, ahora);
			return;
		}
		if (si && primera.chica()) {
			primera.abre = ahora;
			primera.primera = primera.voto() ? ahora : ahora - PAUSA / 2; // En la votación, una segunda pulsación sin querer ya elegiría un juego.
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
			return;
		}
		if (si && primera.que.id().equals(APUNTADO)) { // Ya participa: la misma tecla enseña y oculta el detalle.
			primera.abre = 0;
			primera.cierra = ahora;
			primera.primera = ahora - PAUSA / 2;
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
			return;
		}
		if (si && primera.voto()) {
			votar(mc, primera, 0, ahora);
			return;
		}
		contestar(mc, primera, si, ahora);
	}

	/** La tarjeta sigue: el servidor contesta con el voto ya contado. */
	private static void votar(Minecraft mc, Tarjeta t, int cual, long ahora) {
		if (!TarjetaVotacion.elige(t) || cual >= TarjetaVotacion.opciones()) {
			return;
		}
		t.primera = ahora - PAUSA / 2;
		if (ClientPlayNetworking.canSend(RespuestaPayload.TYPE)) {
			ClientPlayNetworking.send(new RespuestaPayload(VOTACION + ":" + cual, true));
		}
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2F));
	}

	/** Cada cosa que se puede aceptar, con su tecla: la primera tarjeta y las que se ven debajo. */
	private static void repartir(long ahora) {
		int vistas = 0, i = 0;
		for (Tarjeta t : TODAS) {
			t.tecla = null;
			if (t.seVa == 0 && vistas++ <= DEBAJO && t.contesta() && i < TECLAS.length) {
				dar(i, t, ahora);
				t.tecla = TECLAS[i++];
				if (i == 1 && TarjetaVotacion.elige(t)) { // Cada juego, con la suya.
					while (i < TECLAS.length) {
						dar(i++, t, ahora);
					}
				}
			}
		}
		while (i < TECLAS.length) {
			dar(i++, null, ahora);
		}
	}

	private static void dar(int i, Tarjeta t, long ahora) {
		if (DUENOS[i] != t) {
			DUENOS[i] = t;
			DESDE[i] = ahora;
		}
	}

	private static void contestar(Minecraft mc, Tarjeta t, boolean si, long ahora) {
		ultima = t;
		t.acepta = si;
		t.seVa = ahora + (si && t.que.id().startsWith(PIDE) ? CONVIERTE : 0);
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

	private static boolean pulsada(KeyMapping tecla) {
		boolean si = false;
		while (tecla.consumeClick()) {
			si = true;
		}
		return si;
	}

	// ---- Dibujo ----

	private static void dibujar(GuiGraphicsExtractor g, DeltaTracker reloj) {
		Minecraft mc = Minecraft.getInstance();
		if (TODAS.isEmpty() || mc.player == null || aparte.test(mc.gui.screen())) {
			return;
		}
		Pintor p = new Pintor(g);
		pintar(p, reloj.getRealtimeDeltaTicks(), 0, arriba(p));
		p.fin();
	}

	/** La pantalla que lo tapa todo y las dibuja ella misma, encima: el mapa. */
	static Predicate<Object> aparte = pantalla -> false;

	/** Lo que se contesta con una tecla, y dónde se ha dibujado: sobre el mapa, donde hay ratón, también se pulsa. */
	record Pulsable(float x, float y, float w, float h, KeyMapping tecla) {
		void pulsar() {
			KeyMapping.click(KeyMappingHelper.getBoundKeyOf(this.tecla));
		}
	}

	private static final List<Pulsable> PULSABLES = new ArrayList<>();

	static List<Pulsable> pulsables() {
		return PULSABLES;
	}

	static void pulsable(float x, float y, float w, float h, KeyMapping tecla) {
		PULSABLES.add(new Pulsable(x, y, w, h, tecla));
	}

	/** Con una pantalla abierta, el juego no atiende estas teclas: el mapa se las pasa. @return si era una de ellas y hay algo que contestar */
	static boolean tecla(KeyEvent e) {
		if (!TODAS.isEmpty()) {
			for (KeyMapping t : List.of(ACEPTAR, RECHAZAR, SEGUNDA, TERCERA)) {
				if (t.matches(e)) {
					KeyMapping.click(KeyMappingHelper.getBoundKeyOf(t));
					return true;
				}
			}
		}
		return false;
	}

	/** @param corre cuánto se apartan del borde derecho. @return dónde termina la última, o y si no hay ninguna */
	static float pintar(Pintor p, float tics, float corre, float y) {
		PULSABLES.clear();
		long ahora = Util.getMillis();
		boolean completa = true;
		int resumidas = 0, ocultas = 0;
		for (Tarjeta t : TODAS) {
			boolean seVa = t.seVa != 0;
			if (seVa && t.primera == 0) {
				continue; // Se retira una que esperaba: no hay nada que despedir.
			}
			if (!seVa && !completa && resumidas == DEBAJO) {
				ocultas++;
				if (t.aviso()) { // Le toca su tiempo cuando se vea.
					t.acaba = ahora + t.que.total() * 50L;
				}
				continue;
			}
			float entra = t.enSuSitio ? 1 : suave((ahora - t.llega) / (float) ENTRA), sale = seVa ? suave((ahora - t.seVa) / (float) SALE) : 0;
			// Las de debajo suben poco a poco cuando la primera se va.
			t.y = Float.isNaN(t.y) || Math.abs(t.y - y) < 0.5F ? y : t.y + (y - t.y) * Math.min(1, tics * 0.45F);
			float x = p.ancho - MARGEN - corre - ANCHO + 26 * (1 - entra) + 26 * sale;
			p.alfa = entra * (1 - sale);
			t.entera = seVa ? t.entera : completa;
			float alto = t.logro != null ? logro(p, t, x, t.y) : t.fina() ? fina(p, t, x, t.y) : t.viaje() ? t.entera ? viaje(p, t, x, t.y, ahora) : resumida(p, t, x, t.y, ahora) : t.aviso() ? dorada(p, t, x, t.y) : t.juego() ? TarjetaJuego.dibujar(p, t, x, t.y, completa || seVa ? t.ampliada(ahora) : 0, ahora) : t.voto() ? TarjetaVotacion.dibujar(p, t, x, t.y, completa || seVa ? t.ampliada(ahora) : 0, ahora) : t.discreta() && ahora - t.abre >= CRECE && t.abre != 0 && (seVa || completa) ? entera(p, t, x, t.y, ahora) : t.discreta() ? chica(p, t, x + ANCHO, t.y, ahora, completa || seVa) : seVa || completa ? entera(p, t, x, t.y, ahora) : resumida(p, t, x, t.y, ahora);
			t.alto = alto;
			if (seVa && ahora >= t.seVa) { // La que se va a convertir en otra conserva su sitio.
				continue;
			}
			resumidas += completa ? 0 : 1;
			completa = false;
			y += alto + HUECO;
		}
		p.alfa = 1;
		if (ocultas > 0) {
			String mas = "Y " + ocultas + " más";
			int w = p.mide("gruesa_10", mas) + 18;
			p.caja(p.ancho - MARGEN - corre - w, y, w, 19, 9.5F, PANEL);
			p.texto("gruesa_10", mas, p.ancho - MARGEN - corre - w + 9, y + 13, SUAVE);
			y += 19 + HUECO;
		}
		return y;
	}

	/** Debajo de los iconos de los efectos: una fila para los buenos y otra para los malos. */
	private static float arriba(Pintor p) {
		int filas = 0;
		for (MobEffectInstance e : Minecraft.getInstance().player.getActiveEffects()) {
			if (e.showIcon()) {
				filas = Math.max(filas, e.getEffect().value().isBeneficial() ? 1 : 2);
			}
		}
		float efectos = filas == 0 ? 0 : 26 * filas / p.unidad();
		// Los demás avisos de Minecraft salen en esta misma esquina: mientras haya alguno, las tarjetas empiezan debajo y no lo tapan.
		float avisos = ((ToastManagerAccessor) Minecraft.getInstance().gui.toastManager()).calvoscraft$ocupados().length() * ALTO_AVISO / p.unidad();
		// En una ventana estrecha, la tarjeta llega hasta las barras que hay arriba en el centro: se pone debajo.
		float barras = Rotulos.debajoDeBarras(p.ancho / 2F - MARGEN - ANCHO);
		return Math.max(MARGEN + efectos, Math.max(barras == 0 ? 0 : barras + HUECO, avisos == 0 ? 0 : avisos + HUECO));
	}

	private static float suave(float k) {
		k = Math.clamp(k, 0, 1);
		return 1 - (1 - k) * (1 - k);
	}

	static String segundos(Tarjeta t, long ahora) {
		return Math.max(0, (t.acaba - ahora + 999) / 1000) + " s";
	}

	/** La banda azul: de qué va, lo que queda y su barra. */
	static void cabecera(Pintor p, Tarjeta t, String apartado, float x, float y, long ahora) {
		cabecera(p, apartado, t.informa() ? "" : segundos(t, ahora), x, y, AZULES, Math.clamp((t.acaba - ahora) / (t.que.total() * 50F), 0, 1));
	}

	/** @param queda cuánto se llena la barra, de 0 a 1 */
	private static void cabecera(Pintor p, String apartado, String s, float x, float y, int[] colores, float queda) {
		p.caja(x, y, ANCHO, CABECERA, 12, colores[0], colores[1], true);
		p.caja(x, y + CABECERA - 13, ANCHO, 13, 0, colores[0], colores[1], true);
		int ws = p.mide("gruesa_13", s);
		p.texto("gruesa_10", p.recortar("gruesa_10", apartado, ANCHO - 40 - ws), x + 14, y + 17.5F, colores[4]);
		p.texto("gruesa_13", s, x + ANCHO - 14 - ws, y + 18.5F, BLANCO);
		p.caja(x, y + CABECERA, ANCHO, 3, 0, 0xFF0A1022);
		p.caja(x, y + CABECERA, ANCHO * queda, 3, 0, colores[2], colores[3], true);
	}

	private static float entera(Pintor p, Tarjeta t, float x, float y, long ahora) {
		List<String> detalle = partir(p, t.que.detalle(), ANCHO - 72);
		float cuerpo = cuerpo(detalle), alto = alto(p, t);
		p.caja(x - 1, y + 3, ANCHO + 2, alto + 1, 13, 0x55000000);
		p.caja(x, y, ANCHO, alto, 12, PANEL, PANEL2, false);
		cabecera(p, t, t.que.apartado(), x, y, ahora);
		quien(p, t, detalle, x, y + CABECERA + 3 + 10);
		botones(p, t, x, y + CABECERA + 3 + 10 + cuerpo + 8);
		return alto;
	}

	/** Su cara o su dibujo y, al lado, el título y el detalle. */
	private static void quien(Pintor p, Tarjeta t, List<String> detalle, float x, float cy) {
		float cuerpo = cuerpo(detalle), ty = cy + (cuerpo - 15 * detalle.size() - 14) / 2 + 12;
		retrato(p, t.que, x + 12, cy + (cuerpo - 44) / 2, 44, PANEL);
		p.texto("gruesa_15", p.recortar("gruesa_15", t.que.titulo(), ANCHO - 72), x + 64, ty, BLANCO);
		for (String l : detalle) {
			p.texto("fina_12", l, x + 64, ty += 15, SUAVE);
		}
	}

	private static void botones(Pintor p, Tarjeta t, float x, float by) {
		float medio = (ANCHO - 24 - 8) / 2F;
		boton(p, ACEPTAR, t.que.aceptar(), x + 12, by, medio, true, t.acepta != null && t.acepta);
		boton(p, RECHAZAR, t.que.rechazar(), x + 12 + medio + 8, by, medio, false, t.acepta != null && !t.acepta);
	}

	private static int[] colores(Tarjeta t) {
		return !t.viaje() || t.va() ? AZULES : t.que.figura().equals(LLEGA) ? VERDES : ROJOS;
	}

	/** Cómo va el viaje de quien viene. Al cambiar de estado, la cabecera pasa de un color a otro, el borde brilla y la tarjeta crece o encoge. */
	private static float viaje(Pintor p, Tarjeta t, float x, float y, long ahora) {
		List<String> detalle = partir(p, t.que.detalle(), ANCHO - 72);
		float cuerpo = cuerpo(detalle), alto = CABECERA + 3 + 10 + cuerpo + 10 + (t.contesta() ? BOTON + 8 : 0), alfa = p.alfa;
		float k = t.cambia == 0 ? 1 : suave((ahora - t.cambia) / (float) CRECE);
		alto = t.antes == 0 ? alto : t.antes + (alto - t.antes) * k;
		int[] hacia = colores(t), c = new int[hacia.length];
		for (int i = 0; i < c.length; i++) {
			c[i] = ARGB.srgbLerp(k, AZULES[i], hacia[i]);
		}
		p.caja(x - 1, y + 3, ANCHO + 2, alto + 1, 13, 0x55000000);
		p.caja(x, y, ANCHO, alto, 12, PANEL, PANEL2, false);
		boolean cuenta = t.va() || t.contesta();
		cabecera(p, t.que.apartado(), cuenta ? segundos(t, ahora) : "", x, y, c, cuenta ? Math.clamp((t.acaba - ahora) / (t.que.total() * 50F), 0, 1) : 1);
		if (hacia == VERDES) {
			p.icono("hecho", x + ANCHO - 20, y + CABECERA / 2F, 13, BLANCO);
		}
		quien(p, t, detalle, x, y + CABECERA + 3 + 10);
		if (t.contesta()) {
			p.alfa = alfa * k;
			p.recortar(x, y, ANCHO, alto);
			botones(p, t, x, y + CABECERA + 3 + 10 + cuerpo + 8);
			p.sinRecortar();
			p.alfa = alfa;
		}
		borde(p, t, x, y, alto, 12, ahora);
		return alto;
	}

	/** El de un viaje que ha terminado, bien o mal. */
	private static void borde(Pintor p, Tarjeta t, float x, float y, float alto, float radio, long ahora) {
		int[] c = colores(t);
		if (c != AZULES) {
			float brilla = t.cambia == 0 ? 0 : Math.clamp(1 - (ahora - t.cambia) / (float) BRILLA, 0, 1);
			p.borde(x, y, ANCHO, alto, radio, 1 + brilla, TarjetaJuego.con(c[2], .45F + .55F * brilla));
		}
	}

	/** La del concurso: su dibujo, su nombre y la tecla para saber más. Al ampliarse, crece hasta la forma de las demás. */
	private static float chica(Pintor p, Tarjeta t, float derecha, float y, long ahora, boolean primera) {
		float k = t.abre == 0 || !primera ? 0 : suave((ahora - t.abre) / (float) CRECE);
		float w = ANCHO, h = CHICA + (alto(p, t) - CHICA) * k, x = derecha - w, alfa = p.alfa;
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
		p.texto("fina_10", p.recortar("fina_10", t.que.detalle().split("\\. ")[0].replaceFirst("\\.$", ""), cabe), x + 43, y + 29, SUAVE);
		p.alfa = alfa;
		return h;
	}

	private static float alto(Pintor p, Tarjeta t) {
		return CABECERA + 3 + 10 + cuerpo(partir(p, t.que.detalle(), ANCHO - 72)) + 8 + BOTON + 10;
	}

	static float cuerpo(List<String> detalle) {
		return Math.max(48, 20 + 15 * detalle.size());
	}

	/** La que solo informa: entera si es la primera y, si no, resumida. */
	private static float dorada(Pintor p, Tarjeta t, float x, float y) {
		List<String> detalle = t.entera ? partir(p, t.que.detalle(), ANCHO - 72) : List.of();
		float alto = t.entera ? 52 + 15 * detalle.size() : RESUMIDA, radio = t.entera ? 12 : 10;
		p.caja(x - 1, y + 2, ANCHO + 2, alto + 1, radio + 1, 0x44000000);
		p.caja(x, y, ANCHO, alto, radio, ORO, ORO2, false);
		p.borde(x, y, ANCHO, alto, radio, 1, BRILLO);
		int wp = p.mide("gruesa_10", t.premio);
		if (!t.entera) {
			retrato(p, t.que, x + 9, y + (alto - 22) / 2F, 22, ORO);
			p.texto("gruesa_10", t.premio, x + ANCHO - 12 - wp, y + alto / 2F + 3.5F, TINTA);
			p.texto("gruesa_10", p.recortar("gruesa_10", t.que.titulo(), ANCHO - 64 - wp), x + 40, y + 16, TINTA);
			p.texto("fina_10", p.recortar("fina_10", t.que.apartado(), ANCHO - 64 - wp), x + 40, y + 28, TINTA2);
			return alto;
		}
		retrato(p, t.que, x + 12, y + (alto - 44) / 2, 44, ORO);
		p.texto("gruesa_10", p.recortar("gruesa_10", t.que.apartado(), ANCHO - 76), x + 64, y + 20, TINTA3);
		p.texto("gruesa_10", t.premio, x + ANCHO - 12 - wp, y + 36.5F, TINTA);
		float ty = y + 37;
		p.texto("gruesa_15", p.recortar("gruesa_15", t.que.titulo(), ANCHO - 84 - wp), x + 64, ty, TINTA);
		for (String l : detalle) {
			p.texto("fina_12", l, x + 64, ty += 15, TINTA2);
		}
		return alto;
	}

	/** Un amigo que se ha conectado: su cara y una línea. */
	private static float fina(Pintor p, Tarjeta t, float x, float y) {
		p.caja(x - 1, y + 2, ANCHO + 2, FINA + 1, 9, 0x44000000);
		p.caja(x, y, ANCHO, FINA, 8, ORO, ORO2, false);
		p.borde(x, y, ANCHO, FINA, 8, 1, BRILLO);
		retrato(p, t.que, x + 9, y + (FINA - 16) / 2F, 16, ORO);
		float base = y + FINA / 2F + 4.5F, fin = ANCHO - 12 - p.mide("fina_12", t.que.detalle());
		String nombre = p.recortar("gruesa_13", t.que.titulo(), fin - 32 - 5);
		p.texto("gruesa_13", nombre, x + 32, base, TINTA);
		p.texto("fina_12", t.que.detalle(), x + 32 + p.mide("gruesa_13", nombre) + 5, base, TINTA2);
		return FINA;
	}

	/** Un logro de Minecraft: siempre pequeña y en el azul de la interfaz, para que destaque menos que lo demás. */
	private static float logro(Pintor p, Tarjeta t, float x, float y) {
		p.caja(x - 1, y + 2, ANCHO + 2, RESUMIDA + 1, 11, 0x44000000);
		p.caja(x, y, ANCHO, RESUMIDA, 10, PANEL, PANEL2, false);
		p.objeto(t.logro, x + 20, y + RESUMIDA / 2F, 22);
		int wp = p.mide("gruesa_10", t.premio);
		float cabe = ANCHO - 40 - 12 - (wp == 0 ? 0 : wp + 12);
		p.texto("gruesa_10", t.premio, x + ANCHO - 12 - wp, y + RESUMIDA / 2F + 3.5F, 0xFFFFE08A);
		p.texto("gruesa_10", p.recortar("gruesa_10", t.que.titulo(), cabe), x + 40, y + 16, BLANCO);
		p.texto("fina_10", p.recortar("fina_10", t.que.apartado(), cabe), x + 40, y + 28, SUAVE);
		return RESUMIDA;
	}

	private static float resumida(Pintor p, Tarjeta t, float x, float y, long ahora) {
		p.caja(x - 1, y + 2, ANCHO + 2, RESUMIDA + 1, 11, 0x44000000);
		p.caja(x, y, ANCHO, RESUMIDA, 10, PANEL, PANEL2, false);
		borde(p, t, x, y, RESUMIDA, 10, ahora);
		retrato(p, t.que, x + 9, y + (RESUMIDA - 22) / 2F, 22, PANEL);
		String s = t.va() || t.contesta() ? segundos(t, ahora) : "";
		int ws = p.mide("gruesa_10", s);
		p.texto("gruesa_10", s, x + ANCHO - 12 - ws, y + RESUMIDA / 2F + 3.5F, CLARO);
		float cabe = ANCHO - 40 - 24 - ws;
		if (t.tecla != null) { // La que espera también se puede aceptar, con su propia tecla.
			cabe -= tecla(p, t.tecla, x + ANCHO - 20 - ws, y + (RESUMIDA - 16) / 2F, HUNDIDA, 0xFF4A5F92, BLANCO) + 8;
		}
		p.texto("gruesa_10", p.recortar("gruesa_10", t.que.titulo(), cabe), x + 40, y + 16, BLANCO);
		p.texto("fina_10", p.recortar("fina_10", t.viaje() ? t.que.detalle().replaceFirst(t.contesta() ? ".*\\. " : "(?<=\\.) .*", "") : t.que.detalle(), cabe), x + 40, y + 28, SUAVE);
		return RESUMIDA;
	}

	/** El nombre de una tecla en su recuadro, que acaba en ese punto. @return lo que ocupa */
	static float tecla(Pintor p, KeyMapping cual, float fin, float y, int fondo, int borde, int color) {
		String tecla = p.recortar("gruesa_10", cual.getTranslatedKeyMessage().getString(), 50);
		int w = p.mide("gruesa_10", tecla) + 12;
		p.caja(fin - w, y, w, 16, 4, fondo);
		p.borde(fin - w, y, w, 16, 4, 1, borde);
		p.texto("gruesa_10", tecla, fin - w + 6, y + 11.5F, color);
		PULSABLES.add(new Pulsable(fin - w - 4, y - 6, w + 8, 28, cual));
		return w;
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

	static void boton(Pintor p, KeyMapping cual, String texto, float x, float y, float w, boolean principal, boolean elegido) {
		PULSABLES.add(new Pulsable(x, y, w, BOTON, cual));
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

	/** En cinco líneas como mucho. */
	static List<String> partir(Pintor p, String texto, float cabe) {
		return partir(p, "fina_12", texto, cabe, 5);
	}

	static List<String> partir(Pintor p, String letra, String texto, float cabe, int lineas) {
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
