package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.cliente.BotonPropio.Clase;
import gg.calvos.craft.juego.Reinicio;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

/**
 * Lo que se ve al salir porque llega una actualización (juego/Reinicio): Ivy trabajando con el casco puesto y el aviso de cuándo se puede volver a entrar.
 * Pregunta al servidor cada pocos segundos. Los dibujos los hace herramientas/retrato_ivy_obras.py.
 */
public final class EsperaPropia {
	private static final int ANCHO = 620, ESCENA = 226, MARGEN = 20, FILA = 56, AIRE = 10, VOLVER = 48, SALIR = 38, CINTA = 14;
	private static final int ALTO = ESCENA + MARGEN + FILA + AIRE + 4 + VOLVER + AIRE + SALIR + MARGEN - 2;
	/** Ivy: lo que mide, y cuánto dura cada postura del golpe, en milisegundos. */
	private static final int IVY = 208, IVY_ALTO = 204, GOLPE = 3;
	private static final int[] DURA = {520, 90, 60, 190, 130, 130};
	private static final int CICLO = 1120;
	private static final long PREGUNTA = 5_000, CHISTE = 7_000;
	/** Si no se ha visto apagado, lo que contesta puede ser aún el de antes: no cuenta hasta entonces. Y cuándo se deja entrar aunque no conteste. */
	private static final long SEGURO = 60_000, PACIENCIA = 240_000;
	private static final List<String> CHISTES = List.of(
		"Casco puesto, mazo en mano y ningún plano.",
		"Se ruega no pisar el cemento. Ni probarlo.",
		"Ha sobrado una pieza. Seguro que no era importante.",
		"Las gallinas no colaboran, pero supervisan la obra.",
		"Fuera los bloques viejos. Entran otros iguales.",
		"Si cruje, va bien. Si deja de crujir, corred."
	);

	private final ServerStatusPinger sonda = new ServerStatusPinger();
	private final BotonPropio volver, salir, cerrar, anterior;
	private final long abierta = Util.getMillis();
	private long preguntado = this.abierta - PREGUNTA + 2_000;
	private boolean esperando, apagado, listo, otroModpack;
	private float x, y, w;

	public EsperaPropia() {
		Minecraft mc = Minecraft.getInstance();
		this.volver = new BotonPropio(Clase.DORADO, "Volver a entrar", null, () -> "", () -> CalvosCraftCliente.entrar(mc, new TitleScreen()));
		this.volver.sirve = () -> this.listo || Util.getMillis() - this.abierta > PACIENCIA;
		this.salir = new BotonPropio(Clase.NORMAL, "Volver al menú principal", null, () -> "", () -> mc.gui.setScreen(new TitleScreen()));
		// Si el modpack ha cambiado, lo bueno es volver a abrirlo desde el launcher; con el anterior también se puede entrar.
		this.cerrar = new BotonPropio(Clase.DORADO, "Cerrar el juego", null, () -> "", mc::stop);
		this.anterior = new BotonPropio(Clase.NORMAL, "Entrar con el modpack anterior", null, () -> "", () -> CalvosCraftCliente.entrar(mc, new TitleScreen()));
		this.colocar();
	}

	/** @param motivo lo que ha dicho el servidor al cerrar */
	public static boolean es(Component motivo) {
		return Reinicio.MARCA.equals(motivo.getStyle().getInsertion()) && CalvosCraftCliente.desdeCalvosCraft();
	}

	public List<AbstractButton> botones() {
		return List.of(this.volver, this.salir, this.cerrar, this.anterior);
	}

	private void colocar() {
		Pintor.Medida m = Pintor.Medida.ahora();
		this.w = Math.min(ANCHO, m.ancho() - 24);
		this.x = Math.round((m.ancho() - this.w) / 2);
		this.y = Math.round((m.alto() - ALTO) / 2F);
		float cy = this.y + ESCENA + MARGEN + FILA + AIRE + 4;
		for (BotonPropio b : List.of(this.volver, this.cerrar)) {
			b.colocar(this.x + MARGEN, cy, this.w - 2 * MARGEN, VOLVER, m.unidad());
		}
		for (BotonPropio b : List.of(this.salir, this.anterior)) {
			b.colocar(this.x + MARGEN, cy + VOLVER + AIRE, this.w - 2 * MARGEN, SALIR, m.unidad());
		}
		this.volver.visible = this.salir.visible = !this.otroModpack;
		this.cerrar.visible = this.anterior.visible = this.otroModpack;
	}

	// ---- ¿Ha vuelto? ----

	/** Veinte veces por segundo. */
	public void tic() {
		this.sonda.tick();
		long ahora = Util.getMillis();
		if (this.listo || ahora - this.preguntado < PREGUNTA) {
			return;
		}
		this.apagado |= this.esperando;
		this.esperando = true;
		this.preguntado = ahora;
		Minecraft mc = Minecraft.getInstance();
		ServerData datos = new ServerData("CalvosCraft", CalvosCraftCliente.DIRECCION, ServerData.Type.OTHER);
		EventLoopGroupHolder red = EventLoopGroupHolder.remote(mc.options.useNativeTransport());
		// En otro hilo, como AvisoVersion: buscar la dirección puede tardar.
		Util.nonCriticalIoPool().execute(() -> {
			Thread.currentThread().setContextClassLoader(EsperaPropia.class.getClassLoader());
			try {
				this.sonda.pingServer(datos, () -> {}, () -> mc.execute(() -> this.contesta(datos.motd)), red);
			} catch (Exception e) {
				CalvosCraft.LOG.debug("El servidor aún no contesta", e);
			}
		});
	}

	private void contesta(Component descripcion) {
		this.esperando = false;
		if (this.listo || !this.apagado && Util.getMillis() - this.abierta < SEGURO) {
			return;
		}
		this.listo = true;
		String version = descripcion == null ? null : descripcion.getStyle().getInsertion(); // «modpack/juego»
		this.otroModpack = version != null && version.contains("/") && !version.substring(0, version.indexOf('/')).equals(Modpack.VERSION);
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1, .6F));
	}

	public void cerrar() {
		this.sonda.removeAll();
	}

	// ---- El dibujo ----

	public void dibujar(GuiGraphicsExtractor g, int raton, int altura, float a) {
		this.colocar();
		long ahora = Util.getMillis() - this.abierta;
		VentanaPropia.tintar(Tinte.AZUL);
		Pintor p = new Pintor(g);
		p.caja(0, 0, p.ancho, p.alto, 0, 0x70040A1A, 0xB8040A1A, false);
		VentanaPropia.marco(p, this.x, this.y, this.w, ALTO);
		this.escena(p, ahora);
		this.estado(p, ahora);
		p.fin();
		this.volver.active = this.volver.sirve.getAsBoolean();
		this.botones().forEach(b -> b.extractRenderState(g, raton, altura, a));
	}

	private void escena(Pintor p, long ahora) {
		VentanaPropia.cabecera(p, this.x, this.y, this.w, ESCENA, null, 0, 0);
		float suelo = this.y + ESCENA - CINTA;
		p.recortar(this.x, this.y, this.w, ESCENA);
		p.imagenDe("escena/brillo", this.x - 60, this.y - 40, 380, 320, 0x8CFFE08A);
		int en = (int) (ahora % CICLO), cual = 0;
		while (!this.listo && en >= DURA[cual]) {
			en -= DURA[cual++];
		}
		float ix = this.x + 18, iy = suelo - IVY_ALTO + 2, golpe = cual == GOLPE ? en / (float) DURA[GOLPE] : cual == GOLPE + 1 ? 1 : -1;
		p.imagenDe("obras/" + cual, ix, iy, IVY, IVY_ALTO, 0xFFFFFFFF);
		if (golpe >= 0 && !this.listo) {
			this.chispas(p, ix + 30, iy + 142, Math.min(1, golpe + (cual > GOLPE ? en / 200F : 0)));
		}
		p.sinRecortar();
		this.cinta(p, suelo, ahora);
		VentanaPropia.bajoCabecera(p, this.x, this.y + ESCENA, this.w);

		float tx = ix + IVY + 16, cabe = this.x + this.w - tx - MARGEN;
		List<String> titulo = p.partir("gruesa_26", this.listo ? "¡Obra terminada!" : "Ivy está actualizando CalvosCraft", cabe, 2);
		List<String> chiste = p.partir("fina_14", this.listo ? this.otroModpack ? "He cambiado piezas del modpack. Hay que volver a abrir el juego." : "Ya puedes entrar. Ojo, la pintura está fresca." : CHISTES.get((int) (ahora / CHISTE % CHISTES.size())), cabe - 28, 2);
		float alto = 30 * titulo.size() + 16 + 19 * chiste.size() + 22, base = this.y + (ESCENA - CINTA - alto) / 2 + 24;
		for (String l : titulo) {
			p.texto("gruesa_26", l, tx, base, 0xFFFFFFFF);
			base += 30;
		}
		// Lo que dice Ivy, en su bocadillo.
		float by = base - 14, bh = 19 * chiste.size() + 20;
		p.caja(tx, by, cabe, bh, 10, 0xE6F4F7FF);
		p.girar(tx, by + bh / 2, 1, (float) Math.PI / 4);
		p.caja(-5, -5, 10, 10, 2, 0xE6F4F7FF);
		p.soltar();
		for (int i = 0; i < chiste.size(); i++) {
			p.texto("fina_14", chiste.get(i), tx + 14, by + 24 + 19 * i, 0xFF1C2C4E);
		}
	}

	/** Las que saltan del bloque con cada golpe. @param cuanto de 0, recién dado, a 1 */
	private void chispas(Pintor p, float cx, float cy, float cuanto) {
		for (int i = 0; i < 9; i++) {
			double angulo = Math.PI * (i + .5) / 9;
			float lejos = 14 + (26 + 9 * (i % 3)) * cuanto, lado = (i % 2 == 0 ? 6 : 4) * (1 - .7F * cuanto);
			p.caja(cx - (float) Math.cos(angulo) * lejos * 1.3F - lado / 2, cy - (float) Math.sin(angulo) * lejos + 16 * cuanto * cuanto - lado / 2, lado, lado, 1, i % 3 == 0 ? 0xFFFFFFFF : i % 3 == 1 ? 0xFFFFCC4D : 0xFF8BD06A);
		}
	}

	/** La cinta de obra, que avanza despacio mientras se trabaja. */
	private void cinta(Pintor p, float cy, long ahora) {
		p.caja(this.x, cy, this.w, CINTA, 0, 0xFFFFD45E, 0xFFF0A429, false);
		p.recortar(this.x, cy, this.w, CINTA);
		float corre = this.listo ? 0 : ahora / 60F % 28;
		for (float cx = this.x - 28 + corre; cx < this.x + this.w + 28; cx += 28) {
			p.girar(cx, cy + CINTA / 2F, 1, (float) Math.PI / 4);
			p.caja(-5, -20, 10, 40, 0, 0xFF26201E);
			p.soltar();
		}
		p.sinRecortar();
	}

	private void estado(Pintor p, long ahora) {
		float cy = this.y + ESCENA + MARGEN, tx = this.x + MARGEN + 46, cabe = this.w - 2 * MARGEN - 58;
		VentanaPropia.hueco(p, this.x + MARGEN, cy, this.w - 2 * MARGEN, FILA);
		float late = this.listo ? 1 : .5F + .5F * (float) Math.sin(ahora / 300.0);
		int luz = this.listo ? VentanaPropia.VERDE : VentanaPropia.ORO;
		p.caja(this.x + MARGEN + 16, cy + FILA / 2F - 9, 18, 18, 9, luz & 0xFFFFFF | 0x40000000);
		p.caja(this.x + MARGEN + 20, cy + FILA / 2F - 5, 10, 10, 5, luz & 0xFFFFFF | Math.round(110 + 145 * late) << 24);
		long s = ahora / 1000;
		String titulo = this.listo ? "CalvosCraft ya está en marcha" : "Tu progreso está guardado";
		String frase = !this.listo ? "Aquí te avisaremos cuando puedas entrar. Esperando desde hace " + (s < 60 ? s + " s." : s / 60 + " min y " + s % 60 + " s.")
			: this.otroModpack ? "Abre el juego desde CalvosCraft Launcher para recibir el modpack nuevo." : "La actualización ha terminado.";
		p.desde("gruesa_15", titulo, tx, cy + 25, cabe, VentanaPropia.BLANCO);
		p.desde("fina_12", frase, tx, cy + 42, cabe, VentanaPropia.SUAVE);
	}
}
