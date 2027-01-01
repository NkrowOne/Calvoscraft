package gg.calvos.craft.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.BotonPropio.Clase;
import gg.calvos.craft.mixin.PauseScreenInvoker;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.WorldOptionsScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Util;

/**
 * El menú de Escape, con el diseño de «Mi perfil»: volver, los sitios a los que más se va, cada uno con su figura y su tecla, las opciones y desconectarse.
 * Es el del juego por debajo, para que los mods que lo buscan lo encuentren; aquí solo cambia lo que se ve.
 */
public final class PausaPropia extends PauseScreen {
	private static final int ANCHO = 640, CABECERA = 72, MARGEN = 20, AIRE = 10, VOLVER = 46, TARJETA = 104, PIE = 42, COLUMNAS = 4;
	private static final Supplier<String> SIN_TECLA = () -> "";

	private final List<BotonPropio> tarjetas = new ArrayList<>(), pie = new ArrayList<>();
	private BotonPropio volver;
	private float x, y, w, h;
	private final long abierta = Util.getMillis();

	public PausaPropia() {
		super(true);
	}

	/** La pausa y las opciones del juego, o las nuestras en su lugar. Sin menú (F3 + Escape) se queda la suya, que no dibuja nada. */
	public static Screen cambiar(Screen s) {
		return s instanceof PauseScreen p && p.getClass() == PauseScreen.class && p.showsPauseMenu() ? new PausaPropia() : AjustesPropios.cambiar(s);
	}

	// ---- Lo que hay ----

	@Override
	protected void init() {
		this.tarjetas.clear();
		this.pie.clear();
		this.volver = new BotonPropio(Clase.DORADO, "Volver al juego", null, () -> "Esc", this::onClose);
		this.orden("perfil", "Mi perfil", "perfil", "key.calvoscraft.perfil");
		Arrays.stream(this.minecraft.options.keyMappings).filter(k -> k.getName().equals("gui.xaero_open_map")).findFirst().ifPresent(mapa -> this.tarjetas.add(new BotonPropio(Clase.TARJETA, "Mapa", "descubre", AjustesDelJuego.tecla(mapa.getName()), () -> {
			this.onClose();
			KeyMapping.click(KeyMappingHelper.getBoundKeyOf(mapa));
		})));
		this.orden("amigos", "Amigos", "amigos", null);
		this.orden("novedades", "Novedades", "novedades", "key.calvoscraft.novedades");
		this.pantalla("Progresos", "progresos", "key.advancements", () -> new AdvancementsScreen(this.minecraft.player.connection.getAdvancements(), this));
		this.pantalla("Estadísticas", "clasificacion", null, () -> new StatsScreen(this, this.minecraft.player.getStats()));
		this.pantalla("Jugadores", "vecinos", "key.socialInteractions", () -> new SocialInteractionsScreen(this));
		this.orden("ayuda", "Ayuda", "ayuda", null);
		if (this.minecraft.hasSingleplayerServer()) {
			this.pantalla("Mundo", "salvaje", null, () -> new WorldOptionsScreen(this, this.minecraft.level));
		}
		((PauseScreenInvoker) (Object) this).calvoscraft$anadidos().ifPresent(d -> this.tarjetas.add(new BotonPropio(Clase.TARJETA, d.value().common().computeExternalTitle().getString(), "poste", SIN_TECLA, () -> this.minecraft.player.connection.showDialog(d, this))));
		this.pie.add(new BotonPropio(Clase.NORMAL, "Opciones", "ajustes", SIN_TECLA, () -> this.minecraft.gui.setScreen(new OptionsScreen(this, this.minecraft.options))));
		if (FabricLoader.getInstance().isModLoaded("modmenu")) {
			this.pie.add(new BotonPropio(Clase.NORMAL, "Mods", "taller", SIN_TECLA, () -> this.minecraft.gui.setScreen(mods(this))));
		}
		this.pie.add(new BotonPropio(Clase.SALIR, this.minecraft.isLocalServer() ? "Guardar y salir" : "Desconectarse", null, SIN_TECLA, this::salir));
		this.colocar();
		this.addRenderableWidget(this.volver);
		this.tarjetas.forEach(this::addRenderableWidget);
		this.pie.forEach(this::addRenderableWidget);
	}

	/** Un menú del servidor: en otro no existe, y no sale. */
	private void orden(String orden, String nombre, String figura, String tecla) {
		if (this.minecraft.getConnection() != null && this.minecraft.getConnection().getCommands().getRoot().getChild(orden) != null) {
			this.tarjetas.add(new BotonPropio(Clase.TARJETA, nombre, figura, tecla == null ? SIN_TECLA : AjustesDelJuego.tecla(tecla), () -> this.minecraft.getConnection().sendCommand(orden)));
		}
	}

	private void pantalla(String nombre, String figura, String tecla, Supplier<Screen> cual) {
		this.tarjetas.add(new BotonPropio(Clase.TARJETA, nombre, figura, tecla == null ? SIN_TECLA : AjustesDelJuego.tecla(tecla), () -> this.minecraft.gui.setScreen(cual.get())));
	}

	static Screen mods(Screen anterior) {
		try {
			Class<?> api = Class.forName("com.terraformersmc.modmenu.api.ModMenuApi");
			return (Screen) MethodHandles.publicLookup().findStatic(api, "createModsScreen", MethodType.methodType(Screen.class, Screen.class)).invoke(anterior);
		} catch (Throwable e) {
			CalvosCraft.LOG.warn("Mod Menu ha cambiado: su lista no se abre", e);
			return anterior;
		}
	}

	private void salir() {
		this.minecraft.getReportingContext().draftReportHandled(this.minecraft, this, () -> this.minecraft.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE), true);
	}

	// ---- Dónde va ----

	private void colocar() {
		Pintor.Medida m = Pintor.Medida.ahora();
		int filas = (this.tarjetas.size() + COLUMNAS - 1) / COLUMNAS;
		this.w = Math.min(ANCHO, m.ancho() - 24);
		float sobra = m.alto() - 24 - (CABECERA + MARGEN + VOLVER + AIRE + filas * (TARJETA + AIRE) + PIE + MARGEN), tarjeta = TARJETA + Math.min(0, sobra / filas);
		this.h = CABECERA + MARGEN + VOLVER + AIRE + filas * (tarjeta + AIRE) + PIE + MARGEN;
		this.x = Math.round((m.ancho() - this.w) / 2);
		this.y = Math.round((m.alto() - this.h) / 2);
		float dentro = this.w - 2 * MARGEN, cx = this.x + MARGEN, cy = this.y + CABECERA + MARGEN;
		this.volver.colocar(cx, cy, dentro, VOLVER, m.unidad());
		cy += VOLVER + AIRE;
		float ancho = (dentro - (COLUMNAS - 1) * AIRE) / COLUMNAS;
		for (int i = 0; i < this.tarjetas.size(); i++) {
			// La última fila, si no está llena, se reparte el ancho.
			int f = i / COLUMNAS, suyas = Math.min(COLUMNAS, this.tarjetas.size() - f * COLUMNAS);
			float a = suyas == COLUMNAS ? ancho : (dentro - (suyas - 1) * AIRE) / suyas;
			this.tarjetas.get(i).colocar(cx + i % COLUMNAS * (a + AIRE), cy + f * (tarjeta + AIRE), a, tarjeta, m.unidad());
		}
		cy += filas * (tarjeta + AIRE);
		float a = (dentro - (this.pie.size() - 1) * AIRE) / this.pie.size();
		for (int i = 0; i < this.pie.size(); i++) {
			this.pie.get(i).colocar(cx + i * (a + AIRE), cy, a, PIE, m.unidad());
		}
	}

	// ---- El dibujo ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int raton, int altura, float a) {
		if (this.minecraft.gui.screen() == this) {
			this.extractBlurredBackground(g);
		}
		Pintor p = new Pintor(g);
		p.alfa = Math.min(1, (Util.getMillis() - this.abierta) / 160F);
		p.caja(0, 0, p.ancho, p.alto, 0, VentanaPropia.VELO);
		p.alfa = 1;
		VentanaPropia.tintar(Tinte.AZUL);
		VentanaPropia.marco(p, this.x, this.y, this.w, this.h);
		VentanaPropia.cabecera(p, this.x, this.y, this.w, CABECERA, "ciudad", 780, 72);
		VentanaPropia.bajoCabecera(p, this.x, this.y + CABECERA, this.w);
		boolean nuestro = this.minecraft.getConnection() != null && this.minecraft.getConnection().getCommands().getRoot().getChild("perfil") != null;
		if (nuestro) {
			p.imagen("logo", this.x + MARGEN, this.y + 10, 157, 34, 0xFFFFFFFF);
		} else {
			p.texto("gruesa_26", "Menú del juego", this.x + MARGEN, this.y + 36, 0xFFFFFFFF);
		}
		p.texto("fina_14", this.cuantos(), this.x + MARGEN + 1, this.y + 59, VentanaPropia.ACOMPANA);
		p.fin();
	}

	private String cuantos() {
		if (this.minecraft.hasSingleplayerServer() && !this.minecraft.getSingleplayerServer().isPublished()) {
			return this.minecraft.getSingleplayerServer().getWorldData().getLevelName();
		}
		int n = this.minecraft.getConnection() == null ? 0 : this.minecraft.getConnection().getOnlinePlayers().size();
		return n == 1 ? "1 jugador conectado" : n + " jugadores conectados";
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int raton, int altura, float a) {
		for (var w : this.children()) {
			if (w instanceof BotonPropio b) {
				b.extractRenderState(g, raton, altura, a);
			}
		}
		if (this.rendersNowPlayingToast()) {
			NowPlayingToast.extractToast(g, this.font);
		}
	}

	/** Pulsar fuera de la ventana vuelve al juego, como en las demás. */
	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
		float u = Pintor.Medida.ahora().unidad(), px = (float) e.x() / u, py = (float) e.y() / u;
		if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && (px < this.x || px > this.x + this.w || py < this.y || py > this.y + this.h)) {
			this.onClose();
			return true;
		}
		return super.mouseClicked(e, doble);
	}
}
