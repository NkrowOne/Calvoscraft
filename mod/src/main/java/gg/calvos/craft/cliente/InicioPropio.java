package gg.calvos.craft.cliente;

import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.cliente.BotonPropio.Clase;
import gg.calvos.craft.mixin.TitleScreenAccessor;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.FriendsButton;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * El menú principal, con el diseño del de Escape: el logotipo, entrar a CalvosCraft, los otros sitios a los que se puede ir y salir.
 * Es el del juego por debajo, con sus botones escondidos: los nuestros los pulsan. El paisaje es el suyo.
 */
public final class InicioPropio {
	private static final Identifier LOGO = Identifier.withDefaultNamespace("textures/gui/title/minecraft.png");
	/** El logotipo ocupa el centro de su imagen, de LOGO_ANCHO por LOGO_ALTO, hasta LOGO_SE_VE. */
	private static final int LOGO_ANCHO = 512, LOGO_ALTO = 128, LOGO_SE_VE = 87;
	private static final int ANCHO = 480, ENTRAR = 58, TARJETA = 100, PIE = 42, AIRE = 10, HUECO = 24, AVISO = 34;
	/** Lo que separa de los lados las letras del pie. */
	private static final int PIE_X = 12;
	private static final int TOTAL = LOGO_SE_VE + HUECO + ENTRAR + AIRE + TARJETA + AIRE + PIE;
	private static final Supplier<String> NADA = () -> "";
	private static final String NUMERO = numero();
	private static boolean primera = true;

	private InicioPropio() {
	}

	static void registrar() {
		ScreenEvents.AFTER_INIT.register((mc, pantalla, ancho, alto) -> {
			if (pantalla instanceof TitleScreen && !mc.isDemo()) {
				preparar(mc, pantalla);
			}
		});
	}

	/** El número de la última actualización, que es la primera de las novedades. Vacío si no están. */
	private static String numero() {
		try (InputStream e = InicioPropio.class.getResourceAsStream("/calvoscraft/novedades.json"); Scanner s = new Scanner(e == null ? InputStream.nullInputStream() : e, StandardCharsets.UTF_8)) {
			return s.findWithinHorizon("\"version\": \"([0-9.]+)\"", 2000) == null ? "" : " " + s.match().group(1);
		} catch (IOException e) {
			return "";
		}
	}

	private static float arriba(Pintor.Medida m) {
		return Math.round((m.alto() - TOTAL) / 2F) - 12;
	}

	private static void preparar(Minecraft mc, Screen s) {
		List<AbstractWidget> piezas = Screens.getWidgets(s), suyas = List.copyOf(piezas);
		suyas.forEach(w -> w.visible = false);
		// Los avisos de Realms (noticias, invitaciones, prueba gratuita) se dibujan aparte, y aquí Realms no se usa.
		((TitleScreenAccessor) s).calvoscraft$setRealmsNotificationsScreen(null);

		BotonPropio entrar = new BotonPropio(Clase.DORADO, "Entrar a CalvosCraft", null, NADA, () -> CalvosCraftCliente.entrar(mc, s));
		entrar.frase = AvisoVersion::conectados;
		List<BotonPropio> tarjetas = new ArrayList<>(), pie = new ArrayList<>();
		pulsa(suyas, "menu.singleplayer", tarjetas, Clase.TARJETA, "Un  jugador", "salvaje");   // con un espacio solo, la «j» se pega a la «n»
		pulsa(suyas, "menu.multiplayer", tarjetas, Clase.TARJETA, "Multijugador", "servidor");
		suyas.stream().filter(FriendsButton.class::isInstance).findFirst().ifPresent(w -> tarjetas.add(pulsa((FriendsButton) w, Clase.TARJETA, "Amigos", "amigos", () -> peticiones(mc))));
		tarjetas.add(new BotonPropio(Clase.TARJETA, "Discord", "discord", NADA, () -> ConfirmLinkScreen.confirmLinkNow(s, URI.create(CalvosEnlaces.DISCORD), true)));
		pulsa(suyas, "menu.options", pie, Clase.NORMAL, "Opciones", "ajustes");
		if (FabricLoader.getInstance().isModLoaded("modmenu")) {
			pie.add(new BotonPropio(Clase.NORMAL, "Mods", "taller", NADA, () -> mc.gui.setScreen(PausaPropia.mods(s))));
		}
		pulsa(suyas, "menu.quit", pie, Clase.SALIR, "Cerrar el juego", null);

		Pintor.Medida m = Pintor.Medida.ahora();
		float x = (m.ancho() - ANCHO) / 2F, y = arriba(m) + LOGO_SE_VE + HUECO;
		entrar.colocar(x, y, ANCHO, ENTRAR, m.unidad());
		fila(tarjetas, x, y += ENTRAR + AIRE, TARJETA, m);
		fila(pie, x, y + TARJETA + AIRE, PIE, m);
		piezas.add(entrar);
		piezas.addAll(tarjetas);
		piezas.addAll(pie);
		suyas.stream().filter(PlainTextButton.class::isInstance).findFirst().ifPresent(w -> {
			BotonPropio derechos = pulsa((AbstractButton) w, Clase.LETRAS, w.getMessage().getString(), null, NADA);
			int largo = Pintor.medir("fina_12", w.getMessage().getString());
			derechos.colocar(m.ancho() - largo - PIE_X, m.alto() - 26, largo, 20, m.unidad());
			piezas.add(derechos);
		});
		BotonPropio nueva = new BotonPropio(Clase.AVISO, "Hay una versión nueva del modpack", "actualizar", () -> "Descargar", () -> ConfirmLinkScreen.confirmLinkNow(s, URI.create(CalvosEnlaces.OTROS_LANZADORES), true));
		nueva.visible = false;
		nueva.colocar((m.ancho() - 400) / 2F, 14, 400, AVISO, m.unidad());
		piezas.add(nueva);
		AvisoVersion.avisar(mc, nueva);
		if (primera) {
			primera = false;
			if (CalvosCraftCliente.tocaVolver()) {
				mc.execute(() -> CalvosCraftCliente.entrar(mc, new TitleScreen()));
			}
		}
	}

	private static void fila(List<BotonPropio> l, float x, float y, float h, Pintor.Medida m) {
		float w = (ANCHO - (l.size() - 1) * AIRE) / (float) l.size();
		for (int i = 0; i < l.size(); i++) {
			l.get(i).colocar(x + i * (w + AIRE), y, w, h, m.unidad());
		}
	}

	/** Uno de los nuestros que hace lo que el botón del juego con ese texto. Si otro mod lo ha quitado, tampoco sale. */
	private static void pulsa(List<AbstractWidget> suyas, String texto, List<BotonPropio> donde, Clase clase, String nombre, String figura) {
		suyas.stream().filter(w -> w instanceof AbstractButton && w.getMessage().equals(Component.translatable(texto))).findFirst()
			.ifPresent(w -> donde.add(pulsa((AbstractButton) w, clase, nombre, figura, NADA)));
	}

	private static BotonPropio pulsa(AbstractButton suyo, Clase clase, String nombre, String figura, Supplier<String> tecla) {
		BotonPropio b = new BotonPropio(clase, nombre, figura, tecla, () -> suyo.onPress(new MouseButtonInfo(0, 0)));
		b.sirve = () -> suyo.active;
		return b;
	}

	/** Las solicitudes de amistad de Minecraft que esperan respuesta. */
	private static String peticiones(Minecraft mc) {
		int n = mc.getPlayerSocialManager().isFriendListEnabled() ? mc.getPlayerSocialManager().getIncomingRequests().size() : 0;
		return n == 0 ? "" : String.valueOf(n);
	}

	/** Para la pantalla de conexión perdida: volver a CalvosCraft. @return nada, si la conexión era con otro servidor */
	public static AbstractButton otraVez() {
		Minecraft mc = Minecraft.getInstance();
		return CalvosCraftCliente.desdeCalvosCraft() ? BotonPropio.enPuntos(Clase.DORADO, "Volver a entrar", 200, 20, () -> CalvosCraftCliente.entrar(mc, new TitleScreen())) : null;
	}

	// ---- El dibujo ----

	/** Entre el paisaje y los botones: una sombra que los separa de él, también debajo de las letras del pie. */
	public static void fondo(GuiGraphicsExtractor g) {
		Pintor p = new Pintor(g);
		p.imagenDe("escena/brillo", p.ancho / 2F - 520, p.alto / 2F - 400, 1040, 800, 0xB4040A1A);
		p.caja(0, 0, p.ancho, 90, 0, 0x66040A1A, 0x00040A1A, false);
		p.caja(0, p.alto - 70, p.ancho, 70, 0, 0x00040A1A, 0x99040A1A, false);
		p.fin();
	}

	public static void logotipo(GuiGraphicsExtractor g, float alfa) {
		Pintor p = new Pintor(g);
		p.alfa = alfa;
		p.imagenDeMinecraft(LOGO, (p.ancho - LOGO_ANCHO) / 2F, arriba(Pintor.Medida.ahora()), LOGO_ANCHO, LOGO_ALTO);
		p.fin();
	}

	/** La versión de CalvosCraft y la del juego, abajo a la izquierda. */
	public static void version(GuiGraphicsExtractor g, String juego, float alfa) {
		Pintor p = new Pintor(g);
		p.alfa = alfa;
		p.texto("fina_12", "CalvosCraft" + NUMERO + " · " + juego, PIE_X, p.alto - 12, 0xB8FFFFFF);
		p.fin();
	}

	/** Las frases de los días señalados están en el programa de Minecraft, en inglés. */
	private static final Map<String, String> DE_FIESTA = Map.of("Merry X-mas!", "¡Feliz Navidad!", "Happy new year!", "¡Feliz Año Nuevo!", "OOoooOOOoooo! Spooky!", "¡Uuuuuh! ¡Qué miedo!");

	/** La frase que acompaña al logotipo, al pie de su última letra. @return si nuestra letra tiene todos sus signos */
	public static boolean frase(GuiGraphicsExtractor g, String suya, float alfa) {
		String t = DE_FIESTA.getOrDefault(suya, suya);
		if (!Pintor.tiene(t)) {
			return false;
		}
		Pintor p = new Pintor(g);
		p.alfa = alfa;
		String letra = "gruesa_18";
		for (String otra : List.of("gruesa_15", "gruesa_13", "gruesa_10")) {
			if (p.mide(letra, t) > 210) {
				letra = otra;
			}
		}
		p.girar(p.ancho / 2F + 196, arriba(Pintor.Medida.ahora()) + LOGO_SE_VE + 1, 1 + .035F * Mth.sin(Util.getMillis() / 1000F * Mth.PI * 1.4F), -.16F);
		p.contorno(letra, t, 0, 0, 1.5F, 0xFFFFD45E);
		p.soltar();
		p.fin();
		return true;
	}
}
