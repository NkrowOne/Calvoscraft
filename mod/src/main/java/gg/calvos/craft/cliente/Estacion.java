package gg.calvos.craft.cliente;

import static gg.calvos.craft.cliente.Recipiente.BLANCO;
import static gg.calvos.craft.cliente.Recipiente.ORO;

import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Boceto;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.BlastFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.CartographyTableScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CrafterScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.client.gui.screens.inventory.SmokerScreen;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/** Lo propio de cada ventana con objetos: su color, su figura, la frase de la cabecera y lo que va entre las casillas. El marco, los márgenes y las formas son de {@link Recipiente}. */
enum Estacion {
	INVENTARIO("inventory", Tinte.AZUL, null, 7, 6) {
		@Override
		String titulo(Recipiente r) {
			return "Inventario";
		}

		@Override
		String frase(Recipiente r) {
			return libres(r.pantalla.getMenu().slots.stream().filter(s -> s.index >= 9 && s.index < 45).toList());
		}

		@Override
		boolean rotulada() {
			return false;
		}

		@Override
		float corte(Recipiente r, float y) {
			return r.mio() - 5.5F;
		}

		@Override
		void pintar(Recipiente r) {
			Tinte t = r.tinte;
			// El personaje, en su escenario: con luz detrás y sombra en el suelo.
			r.caja(25.5F, 7.5F, 50, 71, 3.2F, ARGB.srgbLerp(.10F, t.cabecera, 0xFFFFFFFF), ARGB.srgbLerp(.35F, t.cabecera2, t.pie2), false);
			r.p.imagenDe("escena/brillo", r.u(18, true), r.u(4, false), 130, 150, ARGB.color(120, t.cielo));
			r.p.imagenDe("escena/brillo", r.u(32, true), r.u(68, false), 74, 20, 0xB0000000);
			r.borde(25.5F, 7.5F, 50, 71, 3.2F, .5F, ARGB.color(130, t.contorno));
			r.texto("gruesa_13", "Fabricación", 97.5F, 13.5F, t.suave);
			boolean listo = r.hueco(0).hasItem();
			r.resultado(162, 36, 20, listo);
			r.flecha(135.5F, 30, 15, 12, listo ? 1 : 0);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 0 ? 20 : 0;
		}

		@Override
		boolean calla(Recipiente r, Component texto) {
			return false;
		}
	},
	COFRE("generic_54", Tinte.AZUL, "cofre", 17, 8) {
		/** Todo lo que se abre como un cofre: se sabe qué es por su nombre o, si tiene uno puesto por un jugador, por el bloque al que mira. */
		private static String cual(AbstractContainerScreen<?> s) {
			Component titulo = s.getTitle();
			String bloque = Recipiente.juego().hitResult instanceof BlockHitResult h && Recipiente.juego().level != null ? BuiltInRegistries.BLOCK.getKey(Recipiente.juego().level.getBlockState(h.getBlockPos()).getBlock()).getPath() : "";
			return clave(titulo, "enderchest") || clave(titulo, "ender_chest") ? "cofre_ender"
				: clave(titulo, "barrel") || bloque.equals("barrel") && titulo.getContents() instanceof PlainTextContents ? "barril"
				: clave(titulo, "cabinet") ? "armario" : clave(titulo, "basket") ? "cesta" : "cofre";
		}

		@Override
		String figura(Recipiente r) {
			return cual(r.pantalla);
		}

		@Override
		Tinte tinte(AbstractContainerScreen<?> s) {
			return cual(s).equals("cofre_ender") ? Tinte.MORADO : Tinte.AZUL;
		}

		@Override
		String frase(Recipiente r) {
			return libres(r.suyos());
		}
	},
	SHULKER("shulker_box", Tinte.MORADO, "shulker", 17, 8) {
		@Override
		String frase(Recipiente r) {
			return libres(r.suyos());
		}
	},
	TOLVA("hopper", Tinte.AZUL, "tolva", 19, 8) {
		@Override
		String frase(Recipiente r) {
			return libres(r.suyos());
		}
	},
	DISPENSADOR("dispenser", Tinte.AZUL, "dispensador", 16, 8) {
		@Override
		String frase(Recipiente r) {
			return libres(r.suyos());
		}
	},
	MESA("crafting_table", Tinte.ACERO, "mesa", 16, 8) {
		@Override
		String frase(Recipiente r) {
			ItemStack i = r.hueco(0).getItem();
			return !i.isEmpty() ? "Listo: " + i.getHoverName().getString() : r.suyos().stream().anyMatch(s -> s.index > 0 && s.hasItem()) ? "Esta combinación no tiene receta" : "Coloca los materiales";
		}

		@Override
		void pintar(Recipiente r) {
			boolean listo = r.hueco(0).hasItem();
			r.resultado(132, 43, 26, listo);
			r.flecha(89, 35, 24, 16, listo ? 1 : 0);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 0 ? 26 : 0;
		}
	},
	HORNO("furnace", Tinte.BRONCE, "horno", 16, 8) {
		@Override
		String frase(Recipiente r) {
			return fundir(r);
		}

		@Override
		void pintar(Recipiente r) {
			horno(r);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 2 ? 26 : 0;
		}
	},
	ALTO_HORNO("blast_furnace", Tinte.BRONCE, "alto_horno", 16, 8) {
		@Override
		String frase(Recipiente r) {
			return fundir(r);
		}

		@Override
		void pintar(Recipiente r) {
			horno(r);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 2 ? 26 : 0;
		}
	},
	AHUMADOR("smoker", Tinte.BRONCE, "ahumador", 16, 8) {
		@Override
		String frase(Recipiente r) {
			return fundir(r);
		}

		@Override
		void pintar(Recipiente r) {
			horno(r);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 2 ? 26 : 0;
		}
	},
	OLLA("generic_54", "olla", Tinte.BRONCE, "olla", 17, 14) {
		/** Lo que el mod enseña en cada hueco del cofre: lo que se va cociendo, el plato hecho, el botón de las recetas, el fuego, el cuenco y el plato servido. */
		private static final int COCIENDO = 4, HECHO = 6, RECETAS = 18, FUEGO = 20, CUENCO = 23, SERVIDO = 25;

		@Override
		void ordenar(Recipiente r) {
			r.apartar(s -> true);
			for (int i = 0; i < 6; i++) {
				r.llevar(1 + i % 3 + i / 3 * 9, 8 + 18 * (i % 3), 31 + 18 * (i / 3));
			}
			r.llevar(COCIENDO, 64, 40);
			r.llevar(HECHO, 94, 40);
			r.llevar(FUEGO, 94, 63);
			r.llevar(CUENCO, 124, 61);
			r.llevar(SERVIDO, 148, 40);
		}

		private static float parte(Recipiente r) {
			String m = modelo(r.hueco(COCIENDO));
			int i = m.indexOf("progress_cooking_pot_");
			return i < 0 ? 0 : Math.clamp((Integer.parseInt(m.substring(i + 21).replaceAll("\\D.*", "")) - 3) / 22F, 0, 1);
		}

		private static boolean fuego(Recipiente r) {
			return modelo(r.hueco(FUEGO)).endsWith("heated");
		}

		/** El plato está hecho y espera en la olla a que haya en qué servirlo. */
		private static boolean espera(Recipiente r) {
			return r.hueco(HECHO).hasItem() && !r.hueco(CUENCO).hasItem();
		}

		@Override
		String frase(Recipiente r) {
			float parte = parte(r);
			if (parte > 0) {
				return "Cocinando: " + Math.round(parte * 100) + " %";
			}
			if (espera(r)) {
				return "Falta un cuenco para servirlo";
			}
			ItemStack plato = r.hueco(SERVIDO).getItem();
			if (!plato.isEmpty()) {
				return "Listo: " + plato.getHoverName().getString();
			}
			if (IntStream.of(1, 2, 3, 10, 11, 12).noneMatch(i -> r.hueco(i).hasItem())) {
				return "Añade hasta seis ingredientes";
			}
			return fuego(r) ? "Esta combinación no tiene receta" : "Sin calor: enciende un fuego debajo";
		}

		@Override
		void pintar(Recipiente r) {
			Tinte t = r.tinte;
			float parte = parte(r);
			boolean fuego = fuego(r), falta = espera(r), servido = r.hueco(SERVIDO).hasItem();
			r.centrado("gruesa_13", "Ingredientes", 34.5F, 25.5F, 54, t.suave);
			r.centrado("gruesa_13", "Plato", 156, 25.5F, 30, t.suave);
			r.flecha(63.6F, 42.3F, 17, 11.4F, parte);
			r.flecha(123.6F, 42.3F, 17, 11.4F, servido ? 1 : 0);
			// La olla sobre su fuego, y en la boca, el vapor.
			r.p.imagenDe("escena/brillo", r.u(80, true), r.u(56, false), 88, 46, fuego ? ARGB.color(150, 0xFF9A3C) : 0x60000000);
			if (parte > 0) {
				double ahora = System.currentTimeMillis() % 2400 / 2400D;
				r.p.alfa = .35F + .2F * (float) Math.sin(ahora * 2 * Math.PI);
				r.dibujo("vapor", 90, 19.5F - .8F * (float) Math.sin(ahora * 2 * Math.PI), 24, 12, BLANCO);
				r.p.alfa = 1;
			}
			r.dibujo("olla", 82, 29.5F, 40, 34, BLANCO);
			if (fuego) {
				r.dibujo("olla_calor", 82, 29.5F, 40, 34, BLANCO);
			}
			r.llama(95, 64.5F, 14, fuego ? 1 : 0);
			if (r.hueco(HECHO).hasItem()) {
				r.casilla(93, 39, 0xFFA3ABC8, 0x90FFFFFF);
			}
			r.resultado(156, 48, 25, servido);
			if (falta) {
				r.p.imagenDe("escena/brillo", r.u(114, true), r.u(51, false), 72, ARGB.color(130, ORO));
			}
			r.casilla(123, 60, t.casilla, falta ? ORO : ARGB.color(96, t.contorno));
			if (!r.hueco(CUENCO).hasItem()) {
				r.dibujo("cuenco", 124, 61, 16, 16, ARGB.color(falta ? 230 : 150, BLANCO));
			}
			r.texto("gruesa_13", "Cuenco", 144.5F, 71.4F, falta ? ORO : t.suave);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == SERVIDO ? 25 : 0;
		}

		@Override
		boolean propia(Recipiente r, Slot s) {
			return s.index % 9 == 0 || s.index % 9 > 3 || s.index > 12;
		}

		@Override
		boolean oculta(Recipiente r, Slot s) {
			return s.index == COCIENDO || s.index == RECETAS || s.index == FUEGO;
		}

		@Override
		int boton() {
			return RECETAS;
		}
	},
	BALDA("generic_54", "balda", Tinte.AZUL, "estanteria", 17, 13) {
		@Override
		void ordenar(Recipiente r) {
			r.apartar(s -> s.index < 3 || s.index > 5);
		}

		@Override
		String frase(Recipiente r) {
			return expuesto(r, 3);
		}

		@Override
		void pintar(Recipiente r) {
			tabla(r, 36);
		}

		@Override
		boolean propia(Recipiente r, Slot s) {
			return s.index < 3 || s.index > 5;
		}
	},
	BALDA_DOBLE("generic_54", "balda2", Tinte.AZUL, "estanteria", 17, 19) {
		@Override
		void ordenar(Recipiente r) {
			r.apartar(s -> this.propia(r, s));
			for (int i = 0; i < 3; i++) {
				r.llevar(12 + i, 62 + 18 * i, 42);
			}
		}

		@Override
		String frase(Recipiente r) {
			return expuesto(r, 6);
		}

		@Override
		void pintar(Recipiente r) {
			tabla(r, 36);
			tabla(r, 60);
		}

		@Override
		boolean propia(Recipiente r, Slot s) {
			return s.index % 9 < 3 || s.index % 9 > 5;
		}
	},
	/** Lo que ha dejado una persona en un buzón. Lleva el mismo dibujo que la estantería doble. */
	CORREO("generic_54", null, Tinte.CARTON, "buzon", 17, 8) {
		@Override
		String titulo(Recipiente r) {
			return trozo(r.pantalla, "contenedor");
		}

		@Override
		void ordenar(Recipiente r) {
			r.apartar(s -> this.propia(r, s));
		}

		@Override
		String frase(Recipiente r) {
			return expuesto(r, 6);
		}

		@Override
		boolean propia(Recipiente r, Slot s) {
			return s.index % 9 < 3 || s.index % 9 > 5;
		}

		@Override
		boolean oculta(Recipiente r, Slot s) {
			return s.index == VOLVER;
		}

		@Override
		int boton() {
			return VOLVER;
		}

		@Override
		String signo() {
			return "volver";
		}
	},
	BUZON("generic_54", "buzon", Tinte.CARTON, "buzon", 17, -10) {
		private static final int PAGINA = 31;

		@Override
		void ordenar(Recipiente r) {
			r.apartar(s -> s.index >= 27);
		}

		@Override
		String frase(Recipiente r) {
			long n = r.suyos().stream().filter(s -> s.index < 27 && s.hasItem()).count();
			return n == 0 ? "No tienes correo" : n == 1 ? "Tienes correo de 1 persona" : "Tienes correo de " + n + " personas";
		}

		@Override
		boolean propia(Recipiente r, Slot s) {
			return s.index >= 27;
		}

		@Override
		boolean oculta(Recipiente r, Slot s) {
			return s.index == PAGINA;
		}

		@Override
		int boton() {
			return PAGINA;
		}

		@Override
		String signo() {
			return "flecha";
		}
	},
	CUBO("generic_54", "cubo", Tinte.AZUL, "papelera", 17, 8) {
		@Override
		String frase(Recipiente r) {
			return "Cuando se llena, la fila roja se elimina";
		}

		@Override
		void pintar(Recipiente r) {
			r.caja(5.5F, 15.5F, 165, 21, 4, 0xFFB4485A, 0xFF8E3346, false);
			r.borde(5.5F, 15.5F, 165, 21, 4, .5F, 0xFFFF9AA6);
			for (Slot s : r.suyos()) {
				if (s.index < 9) {
					r.casilla(s.x - 1, s.y - 1, 0xFFE39AA4, 0x90FFD5DA);
				}
			}
		}

		@Override
		boolean propia(Recipiente r, Slot s) {
			return s.index < 9;
		}
	};

	/** El botón que lleva de vuelta a la lista del buzón. */
	private static final int VOLVER = 17;

	/** Cómo se llama su dibujo en Minecraft, qué figura lleva en la cabecera, a qué altura empieza lo de dentro y cuánto baja lo del jugador. */
	final String dibujo;
	private final Tinte tinte;
	private final String figura;
	final int contenido, baja;
	/** Cómo se llama en ventanas_mods.json el dibujo que lleva en el título, si es de un mod del servidor. */
	private final String mod;

	Estacion(String dibujo, Tinte tinte, String figura, int contenido, int baja) {
		this(dibujo, null, tinte, figura, contenido, baja);
	}

	Estacion(String dibujo, String mod, Tinte tinte, String figura, int contenido, int baja) {
		this.dibujo = dibujo;
		this.mod = mod;
		this.tinte = tinte;
		this.figura = figura;
		this.contenido = contenido;
		this.baja = baja;
	}

	static Estacion de(AbstractContainerScreen<?> s) {
		return switch (s) {
			case InventoryScreen x -> INVENTARIO;
			case ContainerScreen x -> deMod(x);
			case ShulkerBoxScreen x -> SHULKER;
			case HopperScreen x -> TOLVA;
			case DispenserScreen x -> DISPENSADOR;
			case CraftingScreen x -> MESA;
			case FurnaceScreen x -> HORNO;
			case BlastFurnaceScreen x -> ALTO_HORNO;
			case SmokerScreen x -> AHUMADOR;
			default -> null;
		};
	}

	/** Los muebles de los mods se abren como un cofre, y se sabe cuál es por el dibujo que llevan en el título (juego/VentanasDeMods.java). Los menús del servidor no son de estas. */
	private static Estacion deMod(ContainerScreen s) {
		String suyo = trozo(s, "ventanas_mods");
		if (suyo.isEmpty()) {
			return MenusPropios.es(s) ? null : COFRE;
		}
		for (Estacion e : values()) {
			if (e.mod != null && suyo.startsWith(Datos.MODS.get(e.mod).getAsString())) {
				return e == BALDA_DOBLE && clave(s.getTitle(), "mailbox") ? CORREO : e;
			}
		}
		return null;
	}

	private static final class Datos {
		static final JsonObject MODS = Boceto.json("ventanas_mods.json");
	}

	/** Lo que va escrito en el título con esa letra nuestra. */
	static String trozo(Screen s, String letra) {
		FontDescription cual = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, letra));
		StringBuilder b = new StringBuilder();
		s.getTitle().visit((estilo, texto) -> {
			if (estilo.getFont().equals(cual)) {
				b.append(texto);
			}
			return Optional.empty();
		}, Style.EMPTY);
		return b.toString();
	}

	/** Si el texto, o algo de dentro, es una traducción cuya clave lleva eso. */
	private static boolean clave(Component c, String que) {
		if (c.getContents() instanceof TranslatableContents t && (t.getKey().contains(que) || Arrays.stream(t.getArgs()).anyMatch(a -> a instanceof Component d && clave(d, que)))) {
			return true;
		}
		return c.getSiblings().stream().anyMatch(d -> clave(d, que));
	}

	Tinte tinte(AbstractContainerScreen<?> s) {
		return this.tinte;
	}

	String figura(Recipiente r) {
		return this.figura;
	}

	String titulo(Recipiente r) {
		return this.mod == null ? r.pantalla.getTitle().getString() : trozo(r.pantalla, "contenedor");
	}

	/** Cómo va o qué falta, en la cabecera. */
	String frase(Recipiente r) {
		return null;
	}

	/** Mueve las casillas que haga falta. */
	void ordenar(Recipiente r) {
	}

	/** Lo que hay entre las casillas, y detrás. */
	void pintar(Recipiente r) {
	}

	/** Lo que mide la casilla de lo que se recoge, que se dibuja aparte; 0 en las demás. */
	float lado(Recipiente r, Slot s) {
		return 0;
	}

	boolean propia(Recipiente r, Slot s) {
		return this.lado(r, s) > 0;
	}

	/** Las casillas que aquí son un botón o un indicador: el objeto que llevan no se ve, pero se pueden pulsar y dicen lo que son. */
	boolean oculta(Recipiente r, Slot s) {
		return false;
	}

	/** La casilla que hace de botón en la cabecera, o -1. */
	int boton() {
		return -1;
	}

	boolean rotulada() {
		return true;
	}

	float corte(Recipiente r, float y) {
		return y;
	}

	/** Los rótulos del juego que sobran. */
	boolean calla(Recipiente r, Component texto) {
		return texto == Recipiente.juego().player.getInventory().getDisplayName();
	}

	/** Las piezas del juego que aquí ya están dibujadas. */
	boolean calla(String pieza) {
		return pieza.startsWith("container/" + this.dibujo + "/");
	}

	/** Lo que se dibuja en el botón de la cabecera: nombre de textures/gui/recipiente. */
	String signo() {
		return "libro";
	}

	// ---- Lo que comparten varias ----

	/** El dibujo que el servidor ha puesto en esa casilla. */
	private static String modelo(Slot s) {
		Identifier m = s.getItem().get(DataComponents.ITEM_MODEL);
		return m == null ? "" : m.getPath();
	}

	private static String expuesto(Recipiente r, int sitios) {
		long n = r.suyos().stream().filter(s -> s.x >= 0 && s.index != VOLVER && s.hasItem()).count();
		return n == 0 ? "Caben " + sitios + " objetos" : n == sitios ? "Está llena" : n == 1 ? "1 objeto de " + sitios : n + " objetos de " + sitios;
	}

	/** La balda de madera sobre la que se apoyan tres casillas. */
	private static void tabla(Recipiente r, float y) {
		r.caja(54, y + 2, 68, 5, 1.5F, 0x46000000);
		r.caja(54, y, 68, 4.5F, 1.2F, 0xFFC98F55, 0xFF93602F, false);
		r.caja(54.5F, y + .25F, 67, .75F, .3F, 0x80FFE3B8);
	}

	private static String libres(java.util.List<Slot> l) {
		long n = l.stream().filter(s -> !s.hasItem()).count();
		return n == 0 ? "Está lleno" : n == l.size() ? "Está vacío · " + n + " huecos" : n == 1 ? "Queda 1 hueco libre" : "Quedan " + n + " huecos libres";
	}

	private static String fundir(Recipiente r) {
		AbstractFurnaceMenu m = (AbstractFurnaceMenu) r.pantalla.getMenu();
		ItemStack dentro = r.hueco(0).getItem(), hecho = r.hueco(2).getItem();
		if (m.getBurnProgress() > 0 && !dentro.isEmpty()) {
			return dentro.getHoverName().getString() + ": " + Math.round(m.getBurnProgress() * 100) + " %";
		}
		if (!dentro.isEmpty() && !m.isLit() && !r.hueco(1).hasItem()) {
			return "Falta combustible, como carbón";
		}
		return !hecho.isEmpty() ? "Listo: " + hecho.getHoverName().getString() : dentro.isEmpty() ? r.estacion == AHUMADOR ? "Añade un alimento y combustible" : "Añade un material y combustible" : r.estacion == AHUMADOR ? "No se puede cocinar aquí" : "No se puede fundir aquí";
	}

	private static void horno(Recipiente r) {
		AbstractFurnaceMenu m = (AbstractFurnaceMenu) r.pantalla.getMenu();
		r.resultado(124, 43, 26, r.hueco(2).hasItem());
		r.flecha(79, 35, 24, 16, m.getBurnProgress());
		r.llama(56.5F, 36, 14, m.isLit() ? Math.max(.12F, m.getLitProgress()) : 0);
		r.aLaDerecha("gruesa_13", r.estacion == AHUMADOR ? "Alimento" : "Material", 50, 27.3F, r.tinte.suave);
		r.aLaDerecha("gruesa_13", "Combustible", 50, 63.3F, r.tinte.suave);
	}
}
