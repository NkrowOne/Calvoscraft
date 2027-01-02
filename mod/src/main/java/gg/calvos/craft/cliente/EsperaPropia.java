package gg.calvos.craft.cliente;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.cliente.BotonPropio.Clase;
import gg.calvos.craft.juego.Reinicio;
import java.net.URI;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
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
	private static final int ANCHO = 620, ESCENA = 226, MARGEN = 20, FILA = 56, AIRE = 10, VOLVER = 48, SALIR = 38, LINEA = 3;
	private static final int ALTO = ESCENA + MARGEN + FILA + AIRE + 4 + VOLVER + AIRE + SALIR + MARGEN - 2;
	/** Los dibujos y las obras, a su tamaño; aquí se ven a este. */
	private static final JsonObject OBRAS = Boceto.json("espera_obras.json");
	private static final float TAMANO = .45F;
	/** Un golpe: las posturas, lo que dura cada una en milisegundos, y cuándo da. Con cada uno caen unas cuantas piezas. */
	private static final int[] POSTURAS = {0, 2, 3, 4, 5, 6, 7, 8}, DURA = {330, 200, 50, 50, 130, 110, 80, 90};
	private static final int CICLO = 1040, DA = 630, PIEZAS = 3, CAE = 320;
	/** Al acabar cada obra, lo que la celebra, y lo que tarda en irse. */
	private static final int FIESTA = 2_600, SE_VA = 900, COHETE = 2;
	private static final long PREGUNTA = 5_000, CHISTE = 7_000, NOTICIA = 8_000;
	/** Si no se ha visto apagado, lo que contesta puede ser aún el de antes: no cuenta hasta entonces. Y cuándo se deja entrar aunque no conteste. */
	private static final long SEGURO = 60_000, PACIENCIA = 240_000;
	private static final List<String> CHISTES = List.of(
		"Casco puesto, mazo en mano y ningún plano.",
		"Se ruega no pisar el cemento. Ni probarlo.",
		"Ha sobrado una pieza. Seguro que no era importante.",
		"Las gallinas supervisan la obra. No ayudan.",
		"Fuera los bloques viejos. Entran otros iguales.",
		"Si cruje, va bien. Si deja de crujir, corred."
	);
	/** Lo que dice al acabar cada obra. */
	private static final List<String> FINALES = List.of(
		"¡Casa lista! Solo faltan el agua, la luz y el permiso.",
		"¡Torre en pie! Que nadie se apoye en ella.",
		"¡Cohete listo! ¿Alguien ha visto el manual?"
	);
	private static final int BOCADILLO = 0xFFF1F5FF;
	private static final int[] CONFETI = {0xFFFFCC4D, 0xFFFF7A3C, 0xFF7CEBA0, 0xFF9CC7F2, 0xFFCDA6FF, 0xFFFFFFFF};
	/** Respecto al origen del modelo, entre los pies de Ivy, que queda a OX del borde: dónde da el mazo y dónde tiene el cohete el motor. */
	private static final float OX = 268, GOLPE_X = -112, GOLPE_Y = -76, COHETE_X = -192, COHETE_Y = -80;

	private final ServerStatusPinger sonda = new ServerStatusPinger();
	private final BotonPropio volver, salir, cerrar, anterior;
	private final long abierta = Util.getMillis();
	private long preguntado = this.abierta - PREGUNTA + 2_000;
	private boolean esperando, apagado, listo, otroModpack;
	private float x, y, w;
	/** Cuándo volvió el servidor, por dónde va la obra, y lo último que ha dicho Ivy y cuándo. */
	private long acabado, van, desdeDicho;
	private String dicho;
	/** Lo nuevo de la versión que llega: título y frase. Vacío hasta que se sabe, y si no hay. */
	private List<String[]> noticias = List.of();

	public EsperaPropia() {
		Minecraft mc = Minecraft.getInstance();
		this.volver = new BotonPropio(Clase.DORADO, "Volver a entrar", null, () -> "", () -> CalvosCraftCliente.entrar(mc, new TitleScreen()));
		this.volver.sirve = () -> this.listo || Util.getMillis() - this.abierta > PACIENCIA;
		this.salir = new BotonPropio(Clase.NORMAL, "Volver al menú principal", null, () -> "", () -> mc.gui.setScreen(new TitleScreen()));
		// Si el modpack ha cambiado, lo bueno es actualizarlo; con el anterior también se puede entrar.
		this.cerrar = !CalvosCraftCliente.conLauncher() ? new BotonPropio(Clase.DORADO, "Descargar el modpack nuevo", null, () -> "", () -> ConfirmLinkScreen.confirmLinkNow(mc.gui.screen(), URI.create(CalvosEnlaces.OTROS_LANZADORES), true))
			: new BotonPropio(Clase.DORADO, CalvosCraftCliente.launcherReabre() ? "Actualizar y volver a entrar" : "Cerrar el juego", null, () -> "", () -> CalvosCraftCliente.actualizar(mc));
		this.anterior = new BotonPropio(Clase.NORMAL, "Entrar sin actualizar", null, () -> "", () -> CalvosCraftCliente.entrar(mc, new TitleScreen()));
		this.colocar();
		Noticias.pedir().thenAccept(l -> mc.execute(() -> this.noticias = l));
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
		this.acabado = Util.getMillis() - this.abierta;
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
		float suelo = this.y + ESCENA - LINEA;
		p.recortar(this.x, this.y, this.w, ESCENA);
		p.imagenDe("escena/brillo", this.x - 40, this.y - 50, 420, 340, 0x8CFFE08A);
		float ox = this.x + OX, oy = suelo + 2;
		boolean fiesta = this.obra(p, ox, oy, ahora);
		p.sinRecortar();
		// Una línea dorada y lisa, como la barra del aviso.
		p.caja(this.x, suelo, this.w, LINEA, 0, 0xFFFFD45E, 0xFFF0A429, false);
		VentanaPropia.bajoCabecera(p, this.x, this.y + ESCENA, this.w);

		float tx = ox + 62, cabe = this.x + this.w - tx - MARGEN;
		List<String> titulo = p.partir("gruesa_26", this.listo ? "¡Obra terminada!" : "Ivy está actualizando CalvosCraft", cabe, 2);
		long turno = ahora / CHISTE;
		String dice = this.listo ? this.otroModpack ? "Hay piezas nuevas en el modpack. Toca actualizar." : "Ya puedes entrar. Ojo, la pintura está fresca."
			: fiesta ? FINALES.get(this.cual(ahora)) : CHISTES.get((int) (turno % CHISTES.size()));
		if (!dice.equals(this.dicho)) {
			this.dicho = dice;
			this.desdeDicho = ahora;
		}
		List<String> chiste = p.partir("fina_14", dice, cabe - 28, 3);
		// El bocadillo, siempre a la altura de su boca; el título, encima.
		float base = this.y + 82 - 30 * (titulo.size() - 1);
		for (String l : titulo) {
			p.texto("gruesa_26", l, tx, base, 0xFFFFFFFF);
			base += 30;
		}
		// Lo que dice Ivy, en su bocadillo. El pico es la esquina de un cuadrado girado: opacos los dos, son una sola forma.
		float by = base - 16, bh = 19 * chiste.size() + 20, entra = Math.min(1, (ahora - this.desdeDicho) / 260F), brinca = 1 + .05F * (float) Math.sin(Math.PI * entra);
		p.girar(tx, by + 20, brinca, 0);
		p.girar(1, 0, 1, (float) Math.PI / 4);
		p.caja(-7, -7, 14, 14, 2, BOCADILLO);
		p.soltar();
		p.caja(0, -20, cabe, bh, 10, BOCADILLO);
		p.alfa = entra;
		for (int i = 0; i < chiste.size(); i++) {
			p.texto("fina_14", chiste.get(i), 14, 4 + 19 * i, 0xFF1C2C4E);
		}
		p.alfa = 1;
		p.soltar();
	}

	// ---- La obra ----

	private static JsonArray piezas(int cual) {
		return OBRAS.getAsJsonArray("obras").get(cual).getAsJsonArray();
	}

	private static int golpes(int cual) {
		return Math.ceilDiv(piezas(cual).size(), PIEZAS);
	}

	private static int dura(int cual) {
		return golpes(cual) * CICLO + FIESTA + SE_VA;
	}

	/** Cuál toca, y deja en {@link #van} lo que lleva. Al volver el servidor se queda en la que estaba. */
	private int cual(long ahora) {
		long t = this.listo ? this.acabado : ahora;
		for (int i = 0;; i = (i + 1) % OBRAS.getAsJsonArray("obras").size()) {
			if (t < dura(i)) {
				this.van = t;
				return i;
			}
			t -= dura(i);
		}
	}

	/** La isla con lo que está construyendo, e Ivy. @param ox y oy, el origen del modelo, entre sus pies. @return si lo está celebrando */
	private boolean obra(Pintor p, float ox, float oy, long ahora) {
		int cual = this.cual(ahora), golpes = golpes(cual) * CICLO;
		boolean entera = this.van >= golpes;
		// Al acabar la espera, lo que falta cae de golpe. Si la obra se estaba yendo, vuelve.
		long desde = this.listo ? ahora - this.acabado : this.van - golpes, t = this.van;
		float seVa = this.listo ? 0 : Math.clamp((this.van - golpes - FIESTA) / (float) SE_VA, 0, 1);
		boolean fiesta = this.listo || entera;
		float mece = 1.6F * (float) Math.sin(ahora / 900.0);
		int en = (int) (t % CICLO);
		float tiembla = !fiesta && en >= DA ? 1.6F * (float) Math.exp(-(en - DA) / 90.0) : 0;
		float iy = oy + mece + tiembla;
		this.pinta(p, "isla", ox, iy, 1);
		JsonArray piezas = piezas(cual);
		float sube = cual == COHETE ? 260 * seVa * seVa : 0;
		if (cual == COHETE && seVa > 0) {
			this.fuego(p, ox, iy - sube, seVa, ahora);
		}
		for (var e : piezas) {
			JsonArray q = e.getAsJsonArray();
			int orden = q.get(3).getAsInt();
			// Las de un mismo golpe caen una detrás de otra.
			float cae = (t - (orden / PIEZAS * CICLO + DA - CAE + 90 * (orden % PIEZAS))) / (float) CAE;
			if (this.listo) {
				cae = Math.max(cae, (desde - 700F * orden / piezas.size()) / CAE);
			}
			if (cae <= 0) {
				continue;
			}
			cae = Math.min(1, cae);
			float talla = cual == COHETE || seVa == 0 ? 1 : 1 - Math.clamp(seVa * 2 - (float) orden / piezas.size(), 0, 1);
			p.alfa = Math.min(1, cae * 3);
			if (talla > 0) {
				this.pinta(p, "pieza_" + q.get(0).getAsInt(), ox + q.get(1).getAsFloat() * TAMANO, iy + q.get(2).getAsFloat() * TAMANO - 46 * (1 - cae * cae) - sube, talla);
			}
			p.alfa = 1;
		}
		if (fiesta) {
			// Da saltos; cuando ya se puede entrar, con más calma.
			long f = Math.max(0, desde);
			double salto = this.listo && f > 4_000 ? Math.max(0, Math.sin(f / 260.0)) * (f / 1634 % 2) : Math.abs(Math.sin(f / 170.0));
			this.pinta(p, seVa > .4F ? "ivy_0" : this.listo && f > 4_000 && f / 1634 % 2 == 0 ? f % 1634 < 130 ? "ivy_1" : "ivy_0" : salto > .5 ? "ivy_10" : "ivy_9", ox, oy - (seVa > .4F ? 0 : 9 * (float) salto), 1);
			if (f < 2_600) {
				this.confeti(p, ox, oy, f);
			}
		} else {
			int cualPostura = 0;
			for (int queda = en; queda >= DURA[cualPostura]; cualPostura++) {
				queda -= DURA[cualPostura];
			}
			boolean parpadea = cualPostura == 0 && t / CICLO % 3 == 1 && en < 120;
			this.pinta(p, "ivy_" + (parpadea ? 1 : POSTURAS[cualPostura]), ox, oy, 1);
			if (en >= DA && en < DA + 300) {
				this.chispas(p, ox + GOLPE_X, iy + GOLPE_Y, (en - DA) / 300F);
			}
		}
		return fiesta;
	}

	/** Un dibujo de herramientas/retrato_ivy_obras.py, que sabe dónde queda respecto al origen del modelo. */
	private void pinta(Pintor p, String cual, float ox, float oy, float talla) {
		JsonArray d = OBRAS.getAsJsonObject("dibujos").getAsJsonArray(cual);
		float w = d.get(2).getAsInt() * TAMANO, h = d.get(3).getAsInt() * TAMANO;
		// A su tamaño y encogido después: así no se pierde la fracción de cada medida.
		p.girar(ox + d.get(0).getAsFloat() * TAMANO + w * (1 - talla) / 2, oy + d.get(1).getAsFloat() * TAMANO + h * (1 - talla) / 2, TAMANO * talla, 0);
		p.imagenDe("obras/" + cual, 0, 0, d.get(2).getAsInt(), d.get(3).getAsInt(), 0xFFFFFFFF);
		p.soltar();
	}

	/** Las que saltan de la hierba con cada golpe. @param cuanto de 0, recién dado, a 1 */
	private void chispas(Pintor p, float cx, float cy, float cuanto) {
		for (int i = 0; i < 9; i++) {
			double angulo = Math.PI * (i + .5) / 9;
			float lejos = 10 + (20 + 7 * (i % 3)) * cuanto, lado = (i % 2 == 0 ? 5 : 3.5F) * (1 - .7F * cuanto);
			p.caja(cx - (float) Math.cos(angulo) * lejos * 1.3F - lado / 2, cy - (float) Math.sin(angulo) * lejos + 14 * cuanto * cuanto - lado / 2, lado, lado, 1, i % 3 == 0 ? 0xFFFFFFFF : i % 3 == 1 ? 0xFFFFCC4D : 0xFF8BD06A);
		}
	}

	/** Sale de detrás de la obra y cae despacio. */
	private void confeti(Pintor p, float ox, float oy, long f) {
		float s = f / 1000F;
		for (int i = 0; i < 34; i++) {
			float azar = i * .618F % 1, lado = 3.5F + 2 * (i % 3) / 2F;
			double angulo = Math.PI * (.12 + .76 * azar);
			float fuerza = 120 + 70 * (i * .37F % 1), cx = ox - 105 + (float) Math.cos(angulo) * fuerza * s * 1.1F, cy = oy - 130 - (float) Math.sin(angulo) * fuerza * s + 95 * s * s;
			p.alfa = Math.clamp(2.6F - s, 0, .6F) / .6F;
			p.girar(cx, cy, 1, s * (3 + i % 5) + i);
			p.caja(-lado / 2, -lado / 4, lado, lado / 2, 0, CONFETI[i % CONFETI.length]);
			p.soltar();
		}
		p.alfa = 1;
	}

	/** Lo que echa el cohete al irse. */
	private void fuego(Pintor p, float ox, float oy, float seVa, long ahora) {
		for (int i = 0; i < 12; i++) {
			float baja = (ahora / 260F + i / 12F) % 1, lado = 13 * (1 - baja) + 3;
			p.alfa = 1 - baja;
			p.caja(ox + COHETE_X + (i % 4 - 1.5F) * 5 * (1 + baja) - lado / 2, oy + COHETE_Y + 46 * baja - lado / 2, lado, lado, 2, i % 3 == 0 ? 0xFFFFF2B0 : i % 3 == 1 ? 0xFFFFB92E : 0xFFFF7A3C);
		}
		p.alfa = 1;
	}

	private void estado(Pintor p, long ahora) {
		float cy = this.y + ESCENA + MARGEN, tx = this.x + MARGEN + 46, cabe = this.w - 2 * MARGEN - 58;
		VentanaPropia.hueco(p, this.x + MARGEN, cy, this.w - 2 * MARGEN, FILA);
		float late = this.listo ? 1 : .5F + .5F * (float) Math.sin(ahora / 300.0);
		int luz = this.listo ? VentanaPropia.VERDE : VentanaPropia.ORO;
		p.caja(this.x + MARGEN + 16, cy + FILA / 2F - 9, 18, 18, 9, luz & 0xFFFFFF | 0x40000000);
		p.caja(this.x + MARGEN + 20, cy + FILA / 2F - 5, 10, 10, 5, luz & 0xFFFFFF | Math.round(110 + 145 * late) << 24);
		long s = ahora / 1000;
		String titulo = this.listo ? this.otroModpack ? "Hay un modpack nuevo" : "CalvosCraft ya está en marcha" : "Tu progreso está guardado";
		String frase = !this.listo ? "Aquí te avisaremos cuando puedas entrar. Esperando desde hace " + (s < 60 ? s + " s." : s / 60 + " min y " + s % 60 + " s.")
			: !this.otroModpack ? "La actualización ha terminado."
			: !CalvosCraftCliente.conLauncher() ? "Instálalo en tu lanzador y abre el juego otra vez."
			: CalvosCraftCliente.launcherReabre() ? "El launcher lo instala y abre el juego otra vez. Tarda muy poco." : "Abre el juego otra vez desde CalvosCraft Launcher: lo instala solo.";
		// Mientras se espera, se alterna con lo nuevo, de una en una.
		long turno = ahora / NOTICIA, en = ahora % NOTICIA;
		boolean alterna = !this.listo && !this.noticias.isEmpty();
		if (alterna && turno % 2 == 1) {
			String[] n = this.noticias.get((int) (turno / 2 % this.noticias.size()));
			titulo = n[0];
			frase = n[1];
		}
		p.alfa = alterna ? Math.clamp(Math.min(en, NOTICIA - en) / 250F, 0, 1) : 1;
		p.desde("gruesa_15", titulo, tx, cy + 25, cabe, VentanaPropia.BLANCO);
		p.desde("fina_12", frase, tx, cy + 42, cabe, VentanaPropia.SUAVE);
		p.alfa = 1;
	}
}
