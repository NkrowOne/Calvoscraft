package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * El inventario, los cofres, los hornos y las demás pantallas de Minecraft llevan el azul marino de los menús del servidor. Los dibujos salen de herramientas/generar_contenedores.py.
 * Se cambian aquí y no con los archivos del juego porque esos también los recibe quien entra sin el modpack, y allí el texto es gris oscuro y no se leería.
 */
public final class Contenedores {
	/** El gris con el que Minecraft escribe en sus paneles, y el blanco de los nuestros. */
	private static final int GRIS = 0xFF404040, CLARO = 0xFFF4F7FF;
	/** Los marrones de la mesa de encantamientos, sin su transparencia: el nombre de los que se pueden elegir y el de los que no. */
	private static final int RUNAS = 0x685E4A, RUNAS_NO = 0x342F25;
	private static final String DIBUJOS = "textures/gui/", PIEZAS = "contenedor/";
	private static final FontDescription LETRA = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "contenedor"));
	private static final Map<Identifier, Identifier> DIBUJO = new HashMap<>(), PIEZA = new HashMap<>();
	/** Lo que oscurece el juego detrás: menos que Minecraft, que lo tapa casi entero. */
	public static final int VELO = 0x7A081430;
	private static boolean puesto;

	private Contenedores() {
	}

	static void registrar() {
		boolean jei = FabricLoader.getInstance().isModLoaded("jei");
		ScreenEvents.AFTER_INIT.register((mc, pantalla, ancho, alto) -> {
			puesto = cambia(pantalla);
			// Por si entre una y otra ha cambiado de paquetes de recursos.
			DIBUJO.clear();
			PIEZA.clear();
			if (jei) {
				Recetario.olvidar();
			}
			Recipiente.botones(pantalla, jei);
			if (puesto || Recipiente.lleva(pantalla)) {
				ScreenEvents.remove(pantalla).register(s -> {
					puesto = false;
					Recipiente.quitar(s);
					Progresos.quitar(s);
					Sociales.quitar(s);
				});
			}
		});
	}

	/** El mismo texto, con la letra de nuestras ventanas. */
	public static FormattedText conLetra(FormattedText t) {
		return t instanceof Component c ? Component.empty().withStyle(Style.EMPTY.withFont(LETRA)).append(c) : t;
	}

	/** Los menús que llegan con letra propia, del servidor o de un mod, traen ya su dibujo. */
	private static boolean cambia(Screen s) {
		return s instanceof AdvancementsScreen || s instanceof SocialInteractionsScreen
			|| s instanceof AbstractContainerScreen<?> && s.getTitle().visit((estilo, texto) -> estilo.getFont().equals(FontDescription.DEFAULT) ? Optional.empty() : Optional.of(true), Style.EMPTY).isEmpty();
	}

	/** Las ventanas con objetos dejan ver el juego: estas, las de los mods del servidor (juego/VentanasDeMods.java) y las recetas de JEI. */
	public static boolean nitido(Screen s) {
		return puesto || MenusPropios.lleva(s, "ventanas_mods") || s.getClass().getName().startsWith("mezz.jei.");
	}

	/** El dibujo que va en lugar de ese. */
	public static Identifier dibujo(Identifier cual) {
		return puesto && cual.getNamespace().equals("minecraft") && cual.getPath().startsWith(DIBUJOS) ? DIBUJO.computeIfAbsent(cual, c -> {
			String q = c.getPath().substring(DIBUJOS.length());
			Identifier nuestro = Identifier.fromNamespaceAndPath(CalvosCraft.ID, DIBUJOS + PIEZAS + (q.startsWith("container/") ? q.substring(10) : q));
			return cambia(c, nuestro) ? nuestro : c;
		}) : cual;
	}

	/** Lo mismo con las piezas sueltas: pestañas, barras, botones. */
	public static Identifier pieza(Identifier cual) {
		return puesto && cual.getNamespace().equals("minecraft") ? PIEZA.computeIfAbsent(cual, c -> {
			String q = c.getPath().startsWith("container/") ? c.getPath().substring(10) : c.getPath();
			Identifier nuestra = Identifier.fromNamespaceAndPath(CalvosCraft.ID, PIEZAS + q);
			return cambia(archivo(c), archivo(nuestra)) ? nuestra : c;
		}) : cual;
	}

	private static Identifier archivo(Identifier pieza) {
		return pieza.withPath(p -> DIBUJOS + "sprites/" + p + ".png");
	}

	/** Si hay uno nuestro y el suyo es el de serie: el paquete de recursos que haya puesto cada uno se respeta. */
	private static boolean cambia(Identifier suyo, Identifier nuestro) {
		ResourceManager r = Minecraft.getInstance().getResourceManager();
		return r.getResource(nuestro).isPresent() && r.getResource(suyo).filter(x -> x.sourcePackId().equals("vanilla")).isPresent();
	}

	/** Si el fondo de esa ventana es el de Minecraft, y no el de un paquete de recursos que haya puesto el jugador. */
	static boolean deSerie(String ventana) {
		return delJuego("container/" + ventana);
	}

	/** Lo mismo con las que no son de objetos, como los progresos. */
	static boolean delJuego(String dibujo) {
		return Minecraft.getInstance().getResourceManager().getResource(Identifier.withDefaultNamespace(DIBUJOS + dibujo + ".png")).filter(x -> x.sourcePackId().equals("vanilla")).isPresent();
	}

	public static int color(int color) {
		return puesto && color == GRIS ? CLARO : color;
	}

	public static int runas(int color) {
		int c = color & 0xFFFFFF;
		return !puesto || c != RUNAS && c != RUNAS_NO ? color : c == RUNAS ? CLARO : 0xFF7F97C6;
	}

	/** Los rótulos, con la letra de los demás menús. */
	public static Component rotulo(Component texto, int color) {
		return puesto && color == GRIS && texto.getStyle().getFont().equals(FontDescription.DEFAULT) ? texto.copy().withStyle(s -> s.withFont(LETRA)) : texto;
	}
}
