package gg.calvos.craft.cliente;

import static gg.calvos.craft.cliente.Recipiente.BIEN;
import static gg.calvos.craft.cliente.Recipiente.BLANCO;
import static gg.calvos.craft.cliente.Recipiente.FALTA;
import static gg.calvos.craft.cliente.Recipiente.ORO;

import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.red.VestidorPayload.Pieza;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.BeaconScreen;
import net.minecraft.client.gui.screens.inventory.BlastFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.CartographyTableScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CrafterScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.inventory.NautilusInventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.client.gui.screens.inventory.SmokerScreen;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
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
			List<Slot> suyo = r.pantalla.getMenu().slots.stream().filter(s -> s.index >= 9 && s.index < 45).toList();
			String pocos = pocos(suyo);
			Pieza rango = PanelVestidor.rango();
			return PanelVestidor.eligiendo() ? PanelVestidor.frase() : Libro.marcada(r.pantalla) ? FALTA_ALGO : pocos != null ? pocos : rango == null ? libres(suyo) : rango.suya() ? RANGO : SIN_RANGO;
		}

		/** Lo que sale, en la última columna del inventario. Mientras se elige un aura o un título, la lista ocupa el sitio de la fabricación. */
		@Override
		void ordenar(Recipiente r) {
			boolean aparte = PanelVestidor.eligiendo();
			r.llevar(0, aparte ? -3000 : 152, 27);
			for (int i = 0; i < 4; i++) {
				r.llevar(1 + i, aparte ? -3000 : 98 + i % 2 * 18, 18 + i / 2 * 18);
			}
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
			Escenario.detras(r, PanelVestidor.aura());
			if (PanelVestidor.eligiendo()) {
				return;
			}
			r.texto("gruesa_13", "Fabricación", 97.5F, 13.5F, r.tinte.rotulo);
			boolean listo = r.hueco(0).hasItem();
			r.resultado(160, 35, 18, listo);
			r.flecha(135.75F, 31, 12, 8, listo ? 1 : 0);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 0 ? 18 : 0;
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
			return !i.isEmpty() ? "Listo: " + i.getHoverName().getString() : Libro.marcada(r.pantalla) ? FALTA_ALGO : r.suyos().stream().anyMatch(s -> s.index > 0 && s.hasItem()) ? "Esta combinación no tiene receta" : "Coloca los materiales";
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
		void ordenar(Recipiente r) {
			hornear(r);
		}

		@Override
		int correFlecha() {
			return CORRE_HORNO;
		}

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
		void ordenar(Recipiente r) {
			hornear(r);
		}

		@Override
		int correFlecha() {
			return CORRE_HORNO;
		}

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
		void ordenar(Recipiente r) {
			hornear(r);
		}

		@Override
		int correFlecha() {
			return CORRE_HORNO;
		}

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
	FABRICADOR("crafter", Tinte.ACERO, "fabricador", 16, 8) {
		private static final int SALE = 45;

		@Override
		void ordenar(Recipiente r) {
			for (int i = 0; i < 9; i++) {
				r.llevar(i, 30 + 18 * (i % 3), 17 + 18 * (i / 3));
			}
			r.llevar(SALE, 124, 35);
		}

		@Override
		String frase(Recipiente r) {
			ItemStack i = r.hueco(SALE).getItem();
			return !i.isEmpty() ? "Fabricará: " + i.getHoverName().getString() : IntStream.range(0, 9).anyMatch(n -> r.hueco(n).hasItem()) ? "Esta combinación no tiene receta" : "Fabrica al recibir señal de redstone";
		}

		@Override
		void pintar(Recipiente r) {
			boolean listo = r.hueco(SALE).hasItem(), senal = ((CrafterMenu) r.pantalla.getMenu()).isPowered();
			r.resultado(132, 43, 26, listo);
			r.flecha(89, 35, listo, false);
			String t = senal ? "Con señal" : "Sin señal";
			float w = r.p.mide("gruesa_13", t) / 2F, x = 132 - (w + 7) / 2;
			r.caja(x, 62.2F, 5, 5, 2.5F, senal ? 0xFFFF5A4D : ARGB.color(120, 0xFF000000));
			r.borde(x, 62.2F, 5, 5, 2.5F, .5F, senal ? 0xFFFFC0B8 : ARGB.color(150, r.tinte.contorno));
			r.texto("gruesa_13", t, x + 7, 67, senal ? BLANCO : r.tinte.rotulo);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == SALE ? 26 : 0;
		}

		/** Las casillas bloqueadas, en las que no entra nada. */
		@Override
		boolean pieza(Recipiente r, GuiGraphicsExtractor g, String q, int x, int y, int w, int h) {
			if (q.endsWith("/disabled_slot")) {
				Pintor p = Pintor.enPuntos(g);
				p.caja(2 * x + 1, 2 * y + 1, 34, 34, 6.4F, ARGB.srgbLerp(.55F, r.tinte.pie2, 0xFF0A1228));
				p.borde(2 * x + 1, 2 * y + 1, 34, 34, 6.4F, 1, ARGB.color(90, r.tinte.contorno));
				p.imagenDe("recipiente/equis", 2 * x + 10, 2 * y + 10, 16, r.tinte.apagado);
				p.fin();
				return true;
			}
			return super.pieza(r, g, q, x, y, w, h);
		}

		@Override
		String recetas() {
			return "fabricar";
		}
	},
	YUNQUE("anvil", Tinte.ACERO, "yunque", 16, 12) {
		@Override
		void ordenar(Recipiente r) {
			r.llevar(0, 8, 47);
			r.llevar(1, 62, 47);
			r.llevar(2, 147, 47);
		}

		private static String niveles(int n) {
			return n == 1 ? "1 nivel" : n + " niveles";
		}

		@Override
		String frase(Recipiente r) {
			int cuesta = ((AnvilMenu) r.pantalla.getMenu()).getCost(), tiene = Recipiente.juego().player.experienceLevel;
			boolean gratis = Recipiente.juego().player.hasInfiniteMaterials();
			if (!r.hueco(0).hasItem()) {
				return "Coloca el objeto que quieras reparar";
			}
			if (cuesta >= 40 && !gratis) {
				return "!Cuesta " + cuesta + " niveles y el máximo es 39";
			}
			if (!r.hueco(2).hasItem()) {
				return r.hueco(1).hasItem() ? "!No se pueden combinar" : "Añade un material o renómbralo";
			}
			return cuesta > tiene && !gratis ? "!Cuesta " + niveles(cuesta) + " y tienes " + tiene : "Cuesta " + niveles(cuesta) + " · Tienes " + tiene;
		}

		@Override
		void pintar(Recipiente r) {
			Tinte t = r.tinte;
			boolean hay = r.hueco(0).hasItem(), listo = r.hueco(2).hasItem();
			int cuesta = ((AnvilMenu) r.pantalla.getMenu()).getCost();
			// El nombre, que se escribe ahí mismo.
			r.texto("gruesa_13", "Nombre", 8, 26.4F, t.rotulo);
			r.p.alfa = hay ? 1 : .55F;
			r.hueco(36.5F, 16, 132, 16, 3.2F);
			r.p.alfa = 1;
			if (hay) {
				r.borde(36.5F, 16, 132, 16, 3.2F, .5F, ARGB.color(230, t.contorno));
			}
			for (GuiEventListener l : r.pantalla.children()) {
				if (l instanceof EditBox e) {
					CajaDelChat.letra(e);
					e.setRectangle(122, 12, (int) r.x0 + 42, (int) r.y0 + 20);
					// Sin objeto no hay nada que escribir, y el juego deja ahí el cursor.
					e.setVisible(hay);
				}
			}
			r.texto("gruesa_13", "Objeto", 8, 42.4F, t.rotulo);
			r.texto("gruesa_13", "Material o libro", 62, 42.4F, t.rotulo);
			r.signo("mas", 43.5F, 55, 10, t.rotulo);
			r.flecha(98.5F, 47, listo, r.hueco(1).hasItem() && !listo);
			r.resultado(155, 55, 26, listo);
			if (listo && cuesta > 0) {
				r.aLaDerecha("gruesa_13", niveles(cuesta), 168.5F, 77, r.hueco(2).mayPickup(Recipiente.juego().player) ? BIEN : Recipiente.FALTA_LETRA);
			}
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 2 ? 26 : 0;
		}

		@Override
		String recetas() {
			return "yunque";
		}
	},
	HERRERIA("smithing", Tinte.ACERO, "herreria", 16, 12) {
		@Override
		void ordenar(Recipiente r) {
			r.llevar(0, 8, 17);
			r.llevar(1, 8, 37);
			r.llevar(2, 8, 57);
			r.llevar(3, 89, 37);
		}

		@Override
		String frase(Recipiente r) {
			ItemStack sale = r.hueco(3).getItem();
			if (!sale.isEmpty()) {
				return "Listo: " + sale.getHoverName().getString();
			}
			boolean molde = r.hueco(0).hasItem(), pieza = r.hueco(1).hasItem(), mineral = r.hueco(2).hasItem();
			return molde && pieza && mineral ? "!No se puede mejorar así" : molde && pieza ? "Falta el material" : molde ? "Añade el objeto que quieras mejorar" : "Coloca molde, objeto y material";
		}

		@Override
		void pintar(Recipiente r) {
			boolean listo = r.hueco(3).hasItem();
			r.nombre("Molde", 0, true);
			r.nombre("Objeto", 1, true);
			r.nombre("Material", 2, true);
			r.flecha(57, 37, listo, ((SmithingMenu) r.pantalla.getMenu()).hasRecipeError());
			r.resultado(97, 45, 26, listo);
			// Cómo queda puesta.
			r.caja(116, 16, 52.5F, 58, 3.2F, ARGB.srgbLerp(.10F, r.tinte.cabecera, 0xFFFFFFFF), ARGB.srgbLerp(.35F, r.tinte.cabecera2, r.tinte.pie2), false);
			r.p.imagenDe("escena/brillo", r.u(112, true), r.u(14, false), 124, ARGB.color(110, r.tinte.cielo));
			r.borde(116, 16, 52.5F, 58, 3.2F, .5F, ARGB.color(130, r.tinte.contorno));
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 3 ? 26 : 0;
		}

		@Override
		String recetas() {
			return "herreria";
		}
	},
	AFILADORA("grindstone", Tinte.ACERO, "afiladora", 16, 8) {
		@Override
		void ordenar(Recipiente r) {
			r.llevar(0, 65, 17);
			r.llevar(1, 65, 53);
			r.llevar(2, 125, 35);
		}

		@Override
		String frase(Recipiente r) {
			ItemStack sale = r.hueco(2).getItem();
			boolean uno = r.hueco(0).hasItem(), otro = r.hueco(1).hasItem();
			return !sale.isEmpty() ? "Listo: " + sale.getHoverName().getString() : uno && otro ? "!Estos objetos no se pueden unir" : uno || otro ? "Añade otro igual para unirlos" : "Desencanta o repara objetos";
		}

		@Override
		void pintar(Recipiente r) {
			boolean listo = r.hueco(2).hasItem();
			r.nombre("Objeto", 0, false);
			r.nombre("Otro igual", 1, false);
			r.signo("mas", 73, 43, 10, r.tinte.rotulo);
			r.flecha(88, 35, listo, !listo && r.hueco(0).hasItem() && r.hueco(1).hasItem());
			r.resultado(133, 43, 26, listo);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 2 ? 26 : 0;
		}

		@Override
		String recetas() {
			return "afiladora";
		}
	},
	CORTAPIEDRAS("stonecutter", Tinte.ACERO, "cortapiedras", 13, 8) {
		/** Las formas que caben sin barra. */
		private static final int CABEN = 12;

		@Override
		void ordenar(Recipiente r) {
			r.llevar(0, 8, 33);
			r.llevar(1, 147, 33);
		}

		private static int formas(Recipiente r) {
			return r.hueco(0).hasItem() ? ((StonecutterMenu) r.pantalla.getMenu()).getNumberOfVisibleRecipes() : 0;
		}

		/** Con barra, la lista se corre para dejarle sitio; sin ella, va en el centro de su hueco. */
		@Override
		int correLista(Recipiente r) {
			return formas(r) > CABEN ? -6 : 0;
		}

		@Override
		String frase(Recipiente r) {
			StonecutterMenu m = (StonecutterMenu) r.pantalla.getMenu();
			ItemStack sale = r.hueco(1).getItem();
			return !sale.isEmpty() ? "Listo: " + sale.getHoverName().getString() : !r.hueco(0).hasItem() ? "Coloca un bloque de piedra" : m.getNumberOfVisibleRecipes() > 0 ? "Elige la forma en la lista" : "!Este bloque no se puede cortar";
		}

		@Override
		void pintar(Recipiente r) {
			boolean listo = r.hueco(1).hasItem();
			int formas = formas(r);
			r.texto("gruesa_13", "Bloque", 7.5F, 27, r.tinte.rotulo);
			r.hueco(42, 12.5F, 83, 59, 3.2F);
			r.flecha(127.5F, 37, 12, 8, listo ? 1 : 0);
			r.resultado(155, 41, 26, listo);
			if (formas > CABEN) {
				r.carril(111, 14.5F, 55);
			} else if (formas == 0) {
				r.aviso(83.5F, 41, 76, "Aquí aparecen", "las formas");
			}
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 1 ? 26 : 0;
		}

		@Override
		boolean pieza(Recipiente r, GuiGraphicsExtractor g, String q, int x, int y, int w, int h) {
			// El mando del juego recorre 41 puntos y se saldría del carril, que tiene 39.
			int baja = q.contains("/scroller") ? y - Math.round((y - r.y0 - 15) * 2 / 41F) : y;
			return r.hueco(0).hasItem() && lista(r, g, q, x, baja, w, h) || super.pieza(r, g, q, x, y, w, h);
		}

		@Override
		String recetas() {
			return "cortapiedras";
		}
	},
	TELAR("loom", Tinte.ROSA, "telar", 11, 15) {
		@Override
		void ordenar(Recipiente r) {
			r.llevar(0, 8, 12);
			r.llevar(1, 8, 33);
			r.llevar(2, 8, 54);
			r.llevar(3, 148, 58);
		}

		/** Para que quepa el nombre de cada casilla y, sin barra, para que los dibujos vayan en el centro de su recuadro. */
		@Override
		int correLista(Recipiente r) {
			return dibujos(r).size() > 16 ? 10 : 15;
		}

		private static List<Holder<BannerPattern>> dibujos(Recipiente r) {
			return ((LoomMenu) r.pantalla.getMenu()).getSelectablePatterns();
		}

		private static boolean lleno(Recipiente r) {
			return r.hueco(0).getItem().getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY).layers().size() >= 6;
		}

		@Override
		String frase(Recipiente r) {
			ItemStack sale = r.hueco(3).getItem();
			boolean tela = r.hueco(0).hasItem(), tinte = r.hueco(1).hasItem();
			return !sale.isEmpty() ? "Listo: " + sale.getHoverName().getString() : tela && lleno(r) ? "!Ya tiene seis dibujos: no admite más" : tela && tinte ? "Elige un dibujo en la lista" : tela ? "Añade un tinte" : tinte ? "Añade un estandarte" : "Coloca un estandarte y un tinte";
		}

		@Override
		void pintar(Recipiente r) {
			Tinte t = r.tinte;
			boolean listo = r.hueco(3).hasItem(), hay = r.hueco(0).hasItem() && r.hueco(1).hasItem() && !lleno(r);
			r.nombre("Estandarte", 0, 63);
			r.nombre("Tinte", 1, 63);
			r.nombre("Patrón", 2, 63);
			r.hueco(66, 11, 75, 60, 3.2F);
			if (hay) {
				if (dibujos(r).size() > 16) {
					r.carril(127, 13, 56);
				}
				int cual = ((LoomMenu) r.pantalla.getMenu()).getSelectedBannerPatternIndex();
				if (cual >= 0 && cual < dibujos(r).size()) {
					DyeColor c = r.hueco(1).getItem().getOrDefault(DataComponents.DYE, DyeColor.WHITE);
					r.centrado("gruesa_13", I18n.get(dibujos(r).get(cual).value().translationKey() + "." + c.getName()), 103.5F, 79.3F, 76, t.acompana);
				}
			} else {
				r.aviso(103.5F, 41, 68, "Aquí aparecen", "los dibujos");
			}
			r.caja(143.5F, 11, 25, 42, 3.2F, ARGB.srgbLerp(.10F, t.cabecera, 0xFFFFFFFF), ARGB.srgbLerp(.35F, t.cabecera2, t.pie2), false);
			r.borde(143.5F, 11, 25, 42, 3.2F, .5F, ARGB.color(130, t.contorno));
			if (!listo) {
				r.p.imagenDe("sprites/contenedor/slot/banner", r.u(144, true), r.u(20, false), 48, ARGB.color(110, BLANCO));
			}
			r.resultado(156, 66, 22, listo);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 3 ? 22 : 0;
		}

		@Override
		boolean pieza(Recipiente r, GuiGraphicsExtractor g, String q, int x, int y, int w, int h) {
			if (q.startsWith("container/slot/")) {
				// Con la lista corrida hacia la derecha, también lo estarían las siluetas de las casillas.
				Pintor p = Pintor.enPuntos(g);
				p.imagenDe("sprites/contenedor/slot/" + q.substring(15), 2 * (x - this.correLista(r)), 2 * y, 32, BLANCO);
				p.fin();
				return true;
			}
			return r.hueco(0).hasItem() && r.hueco(1).hasItem() && !lleno(r) && lista(r, g, q, x, y, w, h) || super.pieza(r, g, q, x, y, w, h);
		}
	},
	CARTOGRAFIA("cartography_table", Tinte.VERDE, "cartografia", 11, 18) {
		@Override
		void ordenar(Recipiente r) {
			r.llevar(0, 38, 21);
			r.llevar(1, 38, 55);
			r.llevar(2, 147, 38);
		}

		/** Por qué no sale nada de ese mapa con ese material. */
		private static String falla(Recipiente r) {
			MapId cual = r.hueco(0).getItem().get(DataComponents.MAP_ID);
			MapItemSavedData mapa = cual == null ? null : MapItem.getSavedData(cual, Recipiente.juego().level);
			boolean papel = r.hueco(1).getItem().is(Items.PAPER), cristal = r.hueco(1).getItem().is(Items.GLASS_PANE);
			return mapa != null && mapa.locked && cristal ? "!Este mapa ya está bloqueado" : mapa != null && mapa.locked && papel ? "!Un mapa bloqueado no se amplía" : papel ? "!Este mapa ya no se puede ampliar" : "!Este mapa no se puede cambiar así";
		}

		@Override
		String frase(Recipiente r) {
			ItemStack sale = r.hueco(2).getItem();
			boolean mapa = r.hueco(0).hasItem(), otro = r.hueco(1).hasItem();
			return !sale.isEmpty() ? (r.hueco(1).getItem().is(Items.PAPER) ? "Listo: el mapa, ampliado" : r.hueco(1).getItem().is(Items.GLASS_PANE) ? "Listo: el mapa, bloqueado" : "Listo: una copia del mapa") : mapa && otro ? falla(r) : mapa ? "Añade papel, un mapa en blanco o cristal" : "Coloca un mapa dibujado";
		}

		@Override
		void pintar(Recipiente r) {
			r.nombre("Mapa", 0, false);
			r.nombre("Material", 1, false);
			r.signo("mas", 46, 46, 10, r.tinte.rotulo);
			r.hueco(65, 11, 70, 70, 3.2F);
			r.resultado(155, 46, 26, r.hueco(2).hasItem());
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 2 ? 26 : 0;
		}

		/** Los pergaminos del mapa se quedan. */
		@Override
		boolean calla(String pieza) {
			return pieza.equals("container/cartography_table/error");
		}
	},
	POCIONES("brewing_stand", Tinte.MORADO, "pociones", 15, 13) {
		@Override
		void ordenar(Recipiente r) {
			r.llevar(4, 21, 28);
		}

		private static float parte(Recipiente r) {
			BrewingStandMenu m = (BrewingStandMenu) r.pantalla.getMenu();
			return m.getBrewingTicks() > 0 && m.getTotalBrewingTicks() > 0 ? Math.clamp(1 - (float) m.getBrewingTicks() / m.getTotalBrewingTicks(), .01F, 1) : 0;
		}

		@Override
		String frase(Recipiente r) {
			float parte = parte(r);
			if (parte > 0) {
				return "Elaborando: " + Math.round(parte * 100) + " %";
			}
			if (((BrewingStandMenu) r.pantalla.getMenu()).getFuel() == 0 && !r.hueco(4).hasItem()) {
				return "!Falta combustible: polvo de blaze";
			}
			boolean frascos = IntStream.range(0, 3).anyMatch(i -> r.hueco(i).hasItem());
			return !frascos ? "Coloca frascos con agua" : r.hueco(3).hasItem() ? "!No hace efecto: mira las recetas" : "Añade un ingrediente";
		}

		@Override
		void pintar(Recipiente r) {
			Tinte t = r.tinte;
			BrewingStandMenu m = (BrewingStandMenu) r.pantalla.getMenu();
			float parte = parte(r);
			// El combustible y lo que queda de él.
			r.centrado("gruesa_13", "Combustible", 29, 23, 44, t.rotulo);
			r.caja(20.5F, 49, 17, 4, 2, 0x50000000);
			float queda = Math.clamp((float) m.getFuel() / Math.max(20, m.getTotalFuel()), 0, 1);
			if (queda > 0) {
				r.caja(20.5F, 49, Math.max(4, 17 * queda), 4, 2, 0xFFFFC24D, 0xFFF08A2C, false);
			}
			r.borde(20.5F, 49, 17, 4, 2, .5F, ARGB.color(150, t.contorno));
			r.centrado("gruesa_13", m.getFuel() + " / " + Math.max(20, m.getTotalFuel()), 29, 62, 44, t.rotulo);
			// Del ingrediente baja un tubo a cada frasco, que se llena de dorado.
			tubos(r, 0x50000000, 1, .75F);
			tubos(r, ARGB.color(225, t.contorno), 1, 0);
			tubos(r, ORO, parte, 0);
			r.nombre("Ingrediente", 3, true);
			r.nombre("Frascos", 2, true);
		}

		private static void tubos(Recipiente r, int color, float parte, float y) {
			if (parte <= 0) {
				return;
			}
			float baja = Math.min(1, parte / .3F), abre = Math.clamp((parte - .3F) / .5F, 0, 1), cae = Math.clamp((parte - .8F) / .2F, 0, 1);
			r.caja(85.75F, 35 + y, 2.5F, 9 * baja + (abre > 0 ? 13 * Math.clamp((parte - .3F) / .7F, 0, 1) : 0), 1.2F, color);
			if (abre > 0) {
				r.caja(87 - 24.25F * abre, 41.5F + y, 48.5F * abre, 2.5F, 1.2F, color);
			}
			if (cae > 0) {
				r.caja(62.75F, 42.5F + y, 2.5F, 7.5F * cae, 1.2F, color);
				r.caja(108.75F, 42.5F + y, 2.5F, 7.5F * cae, 1.2F, color);
			}
		}

		@Override
		String recetas() {
			return "pociones";
		}
	},
	ENCANTAR("enchanting_table", Tinte.MORADO, "encantar", 14, 8) {
		@Override
		String frase(Recipiente r) {
			EnchantmentMenu m = (EnchantmentMenu) r.pantalla.getMenu();
			ItemStack i = r.hueco(0).getItem();
			int tiene = Recipiente.juego().player.experienceLevel;
			return i.isEmpty() ? "Coloca un objeto y lapislázuli" : i.isEnchanted() ? "!Este objeto ya está encantado" : Arrays.stream(m.costs).allMatch(n -> n == 0) ? "!Este objeto no se puede encantar" : m.getGoldCount() == 0 && !Recipiente.juego().player.hasInfiniteMaterials() ? "Añade lapislázuli" : "Elige un encantamiento · Tienes " + (tiene == 1 ? "1 nivel" : tiene + " niveles");
		}

		@Override
		void pintar(Recipiente r) {
			r.hueco(7.5F, 14, 49, 30, 3.2F);
			if (Arrays.stream(((EnchantmentMenu) r.pantalla.getMenu()).costs).allMatch(n -> n == 0)) {
				r.hueco(60, 14, 108.5F, 56, 3.2F);
				r.aviso(114.25F, 42, 100, "Aquí aparecen", "los encantamientos");
			}
		}
	},
	ALDEANO("villager", Tinte.VERDE, "aldeano", 16, 8) {
		/** Los oficios con figura propia: los de generar_figuras_ventanas.py. */
		private static final Set<String> OFICIOS = Set.of("armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman", "fletcher", "leatherworker", "librarian", "mason", "nitwit", "shepherd", "toolsmith", "wandering_trader", "weaponsmith");

		/** El oficio solo llega al cliente en el título de la ventana. Si el aldeano tiene nombre propio, no se sabe. */
		@Override
		String figura(Recipiente r) {
			String oficio = r.pantalla.getTitle().getContents() instanceof TranslatableContents q ? q.getKey().substring(q.getKey().lastIndexOf('.') + 1) : "";
			return OFICIOS.contains(oficio) ? "aldeano_" + oficio : super.figura(r);
		}

		/** La lista va a la izquierda, de arriba abajo: dónde empieza el primer renglón, lo que mide cada uno y cuántos caben. */
		private static final int LISTA = 26, ALTO = 20, CABEN = 7;

		private static MerchantMenu menu(Recipiente r) {
			return (MerchantMenu) r.pantalla.getMenu();
		}

		private static Recipiente.Trueques lista(Recipiente r) {
			return (Recipiente.Trueques) r.pantalla;
		}

		/** Los que tienen oficio suben de nivel al comerciar; el vendedor ambulante, no. */
		private static boolean nivel(Recipiente r) {
			return menu(r).showProgressBar() && menu(r).getTraderLevel() > 0;
		}

		/** Cuántos faltan de lo que pide, contando lo que lleva el jugador y lo que ya ha puesto. */
		private static int faltan(Recipiente r, ItemCost que, int cuantos) {
			for (Slot s : menu(r).slots) {
				if (s.index != 2 && que.test(s.getItem())) {
					cuantos -= s.getItem().getCount();
				}
			}
			return Math.max(0, cuantos);
		}

		private static boolean vale(Recipiente r, MerchantOffer o) {
			return !o.isOutOfStock() && faltan(r, o.getItemCostA(), o.getCostA().getCount()) == 0 && o.getItemCostB().map(c -> faltan(r, c, o.getCostB().getCount()) == 0).orElse(true);
		}

		private static MerchantOffer elegido(Recipiente r) {
			int cual = lista(r).calvoscraft$elegido();
			return cual < 0 || cual >= menu(r).getOffers().size() ? null : menu(r).getOffers().get(cual);
		}

		@Override
		int sobra() {
			return 8;
		}

		@Override
		float corteDesde() {
			return 102.5F;
		}

		@Override
		void ordenar(Recipiente r) {
			int y = nivel(r) ? 47 : 41;
			r.llevar(0, 136, y);
			r.llevar(1, 156, y);
			r.llevar(2, 219, y);
		}

		@Override
		String frase(Recipiente r) {
			MerchantOffer o = elegido(r);
			ItemStack sale = r.hueco(2).getItem();
			if (!sale.isEmpty()) {
				return "Listo: " + sale.getHoverName().getString();
			}
			if (o == null) {
				return r.hueco(0).hasItem() || r.hueco(1).hasItem() ? "!No hay trato con esos objetos" : "Elige un intercambio de la lista";
			}
			if (o.isOutOfStock()) {
				return menu(r).canRestock() ? "!Agotado: vuelve más tarde" : "!Agotado: no tiene más";
			}
			int a = faltan(r, o.getItemCostA(), o.getCostA().getCount()), b = o.getItemCostB().map(c -> faltan(r, c, o.getCostB().getCount())).orElse(0);
			return a + b == 0 ? "Coloca lo que pide a cambio" : "!Te falta: " + (a > 0 ? a : b) + " × " + (a > 0 ? o.getCostA() : o.getCostB()).getHoverName().getString();
		}

		@Override
		void pintar(Recipiente r) {
			Tinte t = r.tinte;
			MerchantMenu m = menu(r);
			int n = m.getOffers().size(), primero = lista(r).calvoscraft$primero();
			boolean nivel = nivel(r), listo = r.hueco(2).hasItem();
			r.texto("gruesa_13", "Intercambios", 0, 20.5F, t.rotulo);
			r.hueco(-.5F, 24.5F, 98, 143, 3.2F);
			if (n > CABEN) {
				r.aLaDerecha("gruesa_13", (primero + 1) + " a " + (primero + CABEN) + " de " + n, 97.5F, 20.5F, t.rotulo);
				r.caja(91, LISTA + 1, 4, 139, 2, 0x38000000);
			}
			for (GuiEventListener l : r.pantalla.children()) {
				if (l instanceof Button b && b.getHeight() == ALTO && b.getX() == (int) r.x0 + 1) {
					b.setWidth(n > CABEN ? 88 : 95);
				}
			}
			// El nivel y lo que queda para el siguiente se saben al llegar la lista, después de abrirse la ventana.
			this.ordenar(r);
			float y = r.hueco(2).y;
			if (nivel) {
				int grado = m.getTraderLevel();
				boolean sube = VillagerData.canLevelUp(grado);
				r.texto("gruesa_13", "Nivel " + grado + " de 5: " + I18n.get("merchant.level." + grado), 107.5F, 20.5F, t.rotulo);
				float desde = VillagerData.getMinXpPerLevel(grado), hasta = sube ? VillagerData.getMaxXpPerLevel(grado) : desde + 1;
				float lleva = sube ? Math.clamp((m.getTraderXp() - desde) / (hasta - desde), 0, 1) : 1, dara = sube ? Math.clamp((m.getTraderXp() + m.getFutureTraderXp() - desde) / (hasta - desde), 0, 1) : 1;
				r.caja(107.5F, 24.5F, 161, 4.5F, 2.25F, 0x58000000);
				if (dara > lleva) {
					r.caja(107.5F, 24.5F, Math.max(4.5F, 161 * dara), 4.5F, 2.25F, 0xB0FFF3C8);
				}
				if (lleva > 0) {
					r.caja(107.5F, 24.5F, Math.max(4.5F, 161 * lleva), 4.5F, 2.25F, ORO, Recipiente.ORO2, false);
				}
				r.borde(107.5F, 24.5F, 161, 4.5F, 2.25F, .5F, ARGB.color(150, t.contorno));
			}
			r.centrado("gruesa_13", "Tú das", 154, y - 8.5F, 44, t.rotulo);
			r.centrado("gruesa_13", "Recibes", 227, y - 8.5F, 44, t.rotulo);
			MerchantOffer o = elegido(r);
			r.flecha(181, y, listo, !listo && (o == null ? r.hueco(0).hasItem() || r.hueco(1).hasItem() : o.isOutOfStock()));
			r.resultado(227, y + 8, 26, listo);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == 2 ? 26 : 0;
		}

		@Override
		boolean calla(Recipiente r, Component texto) {
			return super.calla(r, texto) || texto.getContents() instanceof TranslatableContents t && t.getKey().startsWith("merchant.");
		}

		@Override
		boolean pieza(Recipiente r, GuiGraphicsExtractor g, String q, int x, int y, int w, int h) {
			if (q.startsWith("widget/button") && h == ALTO && x == (int) r.x0 + 1) {
				int cual = (y - (int) r.y0 - LISTA) / ALTO + lista(r).calvoscraft$primero();
				MerchantOffers l = menu(r).getOffers();
				// El último que se ha pulsado se queda con el foco: solo cuenta si se va con el teclado.
				boolean encima = q.endsWith("_highlighted") && (Recipiente.juego().getLastInputType().isKeyboard() || lista(r).calvoscraft$encima(x, y, w, h));
				Recipiente.opcion(g, r.tinte, x, y, w, h, cual == lista(r).calvoscraft$elegido() ? 2 : encima ? 1 : 0, cual < l.size() && vale(r, l.get(cual)));
				return true;
			}
			if (q.endsWith("/scroller")) {
				Recipiente.mando(g, r.tinte, x, y, w, h, true);
			} else if (q.contains("/trade_arrow")) {
				// Hueca, como en todas las ventanas; maciza y clara, si se puede pagar lo que pide.
				boolean agotado = q.endsWith("_out_of_stock");
				int cual = (y - (int) r.y0 - LISTA) / ALTO + lista(r).calvoscraft$primero();
				MerchantOffers l = menu(r).getOffers();
				Pintor p = Pintor.enPuntos(g);
				if (cual < l.size() && vale(r, l.get(cual))) {
					p.imagenDe("recipiente/flecha", 2 * x - 2, 2 * y + 2.5F, 24, 16, 0x50000000);
					p.imagenDe("recipiente/flecha", 2 * x - 2, 2 * y + 1, 24, 16, BLANCO);
				} else {
					Recipiente.flecha(p, r.tinte, 2 * x - 2, 2 * y + 1, 24, 16, 0);
				}
				if (agotado) {
					p.imagenDe("recipiente/equis", 2 * x + 1, 2 * y, 18, FALTA);
				}
				p.fin();
			} else if (q.endsWith("/discount_strikethrough")) {
				Pintor p = Pintor.enPuntos(g);
				p.caja(2 * x, 2 * y, 2 * w, 3, 1.5F, FALTA);
				p.fin();
			}
			return this.calla(q);
		}
	},
	MONTURA("horse", Tinte.CAMPO, "montura", 17, 8) {
		@Override
		String figura(Recipiente r) {
			String cual = BuiltInRegistries.ENTITY_TYPE.getKey(((Recipiente.Jinete) r.pantalla).calvoscraft$montura().getType()).getPath();
			return switch (cual) {
				case "donkey", "mule", "skeleton_horse", "zombie_horse" -> "montura_" + cual;
				case "llama", "trader_llama" -> "montura_llama";
				case "camel", "camel_husk" -> "montura_camel";
				default -> super.figura(r);
			};
		}

		@Override
		String frase(Recipiente r) {
			return montar(r);
		}

		@Override
		void pintar(Recipiente r) {
			establo(r);
		}

		@Override
		boolean calla(String pieza) {
			return pieza.equals("container/slot") || super.calla(pieza);
		}
	},
	NAUTILO("nautilus", Tinte.CAMPO, "montura_nautilus", 17, 8) {
		@Override
		String frase(Recipiente r) {
			return montar(r);
		}

		@Override
		void pintar(Recipiente r) {
			establo(r);
		}

		@Override
		boolean calla(String pieza) {
			return pieza.equals("container/slot") || super.calla(pieza);
		}
	},
	FARO("beacon", Tinte.MORADO, "faro", 16, -12) {
		/** Dónde va cada botón de los de Minecraft, en su orden: los cinco principales, los dos secundarios, «Hecho» y «Cancelar», que aquí sobra porque cerrar la ventana hace lo mismo. */
		private static final int[][] SITIOS = {{25, 24, 62, 19}, {88, 24, 62, 19}, {25, 44, 62, 19}, {88, 44, 62, 19}, {25, 64, 62, 19}, {156, 24, 67, 19}, {156, 44, 67, 19}, {156, 88, 67, 18}, {-3000, 0, 20, 20}};
		private static final List<Holder<MobEffect>> PODERES = BeaconBlockEntity.BEACON_EFFECTS.stream().flatMap(List::stream).toList();
		private static final int ACTIVAR = 7;

		@Override
		void ordenar(Recipiente r) {
			r.llevar(0, 133, 89);
		}

		private static BeaconMenu menu(Recipiente r) {
			return (BeaconMenu) r.pantalla.getMenu();
		}

		private static Holder<MobEffect> principal(Recipiente r) {
			return ((Recipiente.Poderes) r.pantalla).calvoscraft$principal();
		}

		@Override
		String frase(Recipiente r) {
			int n = menu(r).getLevels();
			return n == 0 ? "!Construye debajo la pirámide para activarlo" : principal(r) == null ? "Elige un poder principal" : !menu(r).hasPayment() ? "Coloca el pago para activarlo" : n >= 4 && ((Recipiente.Poderes) r.pantalla).calvoscraft$secundario() == null ? "Pulsa «Activar» o elige antes el secundario" : "Listo: pulsa «Activar»";
		}

		@Override
		void pintar(Recipiente r) {
			Tinte t = r.tinte;
			int n = menu(r).getLevels(), cual = 0;
			for (GuiEventListener l : r.pantalla.children()) {
				if (l instanceof AbstractWidget b && cual < SITIOS.length) {
					int[] s = SITIOS[cual++];
					b.setRectangle(s[2], s[3], (int) r.x0 + s[0], (int) r.y0 + s[1]);
				}
			}
			r.centrado("gruesa_13", "Nivel", 14.5F, 20, 20, t.rotulo);
			r.centrado("gruesa_13", "Poder principal", 87.5F, 20, 100, t.rotulo);
			r.centrado("gruesa_13", "Secundario · Nivel 4", 189.5F, 20, 67, t.rotulo);
			for (int i = 0; i < 3; i++) {
				r.centrado("gruesa_18", String.valueOf(i + 1), 14.5F, 36.5F + 20 * i, 16, i < n ? BLANCO : t.apagado);
			}
			r.caja(152.75F, 24, .5F, 59, 0, ARGB.color(110, t.filo));
			if (principal(r) == null) {
				// Aquí sale el principal, para doblar su fuerza, en cuanto se elige.
				r.caja(156.5F, 44.5F, 66, 18, 2.5F, ARGB.color(70, t.pie2));
				r.borde(156.5F, 44.5F, 66, 18, 2.5F, .5F, ARGB.color(56, t.contorno));
				r.centrado("gruesa_13", "Principal, nivel II", 189.5F, 55.8F, 62, t.rotulo);
			}
			// La pirámide, con los pisos que tiene hechos.
			r.caja(169.75F, 64.5F, 4.5F, 3.5F, 1, n > 0 ? 0xFF9BE8F4 : ARGB.color(110, t.contorno));
			for (int i = 0; i < 4; i++) {
				float w = 10 + 7 * i, y = 68.5F + 3.75F * i;
				r.caja(172 - w / 2, y, w, 3.25F, .8F, i < n ? ORO : ARGB.color(70, 0xFF000000), i < n ? Recipiente.ORO2 : ARGB.color(70, 0xFF000000), false);
				r.borde(172 - w / 2, y, w, 3.25F, .8F, .5F, i < n ? 0x80FFF3C8 : ARGB.color(110, t.contorno));
			}
			r.texto("gruesa_13", "Pirámide", 192, 72.5F, t.rotulo);
			r.texto("gruesa_13", n + " de 4", 192, 81, n == 4 ? ORO : BLANCO);
			// Con qué se paga: los cinco minerales, sobre un fondo claro en el que se ve hasta el lingote de netherita.
			r.desde("gruesa_13", "Paga con uno:", 7.5F, 99.3F, 41, t.rotulo);
			r.caja(51, 88.5F, 78, 17, 3.2F, ARGB.srgbLerp(.18F, t.casilla, t.rotulo));
			r.borde(51, 88.5F, 78, 17, 3.2F, .5F, ARGB.color(110, t.contorno));
		}

		@Override
		boolean pieza(Recipiente r, GuiGraphicsExtractor g, String q, int x, int y, int w, int h) {
			int cual = IntStream.range(0, SITIOS.length).filter(i -> SITIOS[i][0] + (int) r.x0 == x && SITIOS[i][1] + (int) r.y0 == y).findFirst().orElse(-1);
			if (q.startsWith("container/beacon/button") && cual >= 0) {
				boolean vale = !q.endsWith("_disabled"), encima = q.endsWith("_highlighted");
				Pintor p;
				if (cual == ACTIVAR) {
					p = Pintor.enPuntos(g);
					if (vale) {
						VentanaPropia.dorado(p, 2 * x + 1, 2 * y, 2 * w - 2, 2 * h, encima ? 1 : 0, 0);
					} else {
						p.caja(2 * x + 1, 2 * y, 2 * w - 2, 2 * h - 3, 8, ARGB.color(110, r.tinte.pie2));
						p.borde(2 * x + 1, 2 * y, 2 * w - 2, 2 * h - 3, 8, 1, ARGB.color(90, r.tinte.contorno));
					}
					p.centrado("gruesa_18", "Activar", 2 * x + w, 2 * y + h + 4.5F, 2 * w - 12, vale ? VentanaPropia.TINTA : r.tinte.apagado);
				} else {
					Recipiente.opcion(g, r.tinte, x, y, w, h, q.endsWith("_selected") ? 2 : encima ? 1 : 0, vale);
					p = Pintor.enPuntos(g);
					Holder<MobEffect> que = cual < PODERES.size() ? PODERES.get(cual) : principal(r);
					if (que != null) {
						p.desde("gruesa_13", I18n.get(que.value().getDescriptionId()) + (cual < PODERES.size() ? "" : " II"), 2 * x + 40, 2 * y + h + 4.6F, 2 * w - 44, vale ? BLANCO : r.tinte.apagado);
					}
				}
				p.fin();
				return true;
			}
			if (q.startsWith("mob_effect/")) {
				// El dibujo de un poder que aún no se puede elegir, apagado como su nombre.
				boolean vale = r.pantalla.children().stream().anyMatch(l -> l instanceof AbstractWidget b && b.active && b.getX() == x - 2 && b.getY() == y - 2);
				return !vale && Recipiente.apagada(g, q, x, y, w, h);
			}
			return super.pieza(r, g, q, x, y, w, h);
		}
	},
	/** La mesa de carpintería: la madera, los clavos y el adorno, a la izquierda; los muebles que salen, en la lista; y el elegido, a la derecha. */
	CARPINTERIA("generic_54", "carpinteria", Tinte.ACERO, "carpinteria", 50, 8) {
		private static final int MADERA = 9, CLAVOS = 10, ADORNO = 11, HECHO = 37;
		/** El mod tiene seis filas, pero ninguna mezcla da más de 16 muebles: mixin/CarpinteriaMixin.java avisa si eso cambia. */
		private static final int COLUMNAS = 4, FILAS = 4;
		private static final String[] NOMBRES = {"Tablones", "Clavos", "Adorno"}, DEBAJO = {"cortados", null, "opcional"}, MUESTRAS = {"tablones", "clavos", "adorno"};

		private static boolean deLista(Slot s) {
			return s.index % 9 >= 4 && s.index % 9 < 4 + COLUMNAS && s.index / 9 < FILAS;
		}

		@Override
		void ordenar(Recipiente r) {
			r.apartar(s -> !deLista(s) && s.index != HECHO && (s.index < MADERA || s.index > ADORNO));
			for (int i = 0; i < 3; i++) {
				r.llevar(MADERA + i, 8, 60 + 21 * i);
			}
			for (int i = 0; i < COLUMNAS * FILAS; i++) {
				r.llevar(4 + i % COLUMNAS + 9 * (i / COLUMNAS), 64 + 18 * (i % COLUMNAS), 54 + 18 * (i / COLUMNAS));
			}
			r.llevar(HECHO, 147, 81);
		}

		private static boolean hayMuebles(Recipiente r) {
			return r.hueco(4).hasItem();
		}

		@Override
		String frase(Recipiente r) {
			ItemStack sale = r.hueco(HECHO).getItem();
			boolean madera = r.hueco(MADERA).hasItem(), clavos = r.hueco(CLAVOS).hasItem();
			return !sale.isEmpty() ? "Listo: " + sale.getHoverName().getString() : hayMuebles(r) ? "Elige un mueble de la lista" : madera && clavos ? "!Estos materiales no sirven juntos" : madera ? "Faltan los clavos" : clavos ? "Faltan los tablones cortados" : "Coloca tablones cortados y clavos";
		}

		@Override
		void pintar(Recipiente r) {
			for (int i = 0; i < 3; i++) {
				Slot s = r.hueco(MADERA + i);
				r.casilla(s.x - 1, s.y - 1);
				if (!s.hasItem()) {
					r.dibujo(MUESTRAS[i], s.x, s.y, 16, 16, ARGB.color(FANTASMA, BLANCO));
				}
				if (DEBAJO[i] == null) {
					r.nombre(NOMBRES[i], MADERA + i, 57.5F);
				} else {
					r.desde("gruesa_13", NOMBRES[i], s.x + 21, s.y + 6.8F, 36.5F - s.x, r.tinte.rotulo);
					r.desde("gruesa_13", DEBAJO[i], s.x + 21, s.y + 14.3F, 36.5F - s.x, r.tinte.rotulo);
				}
			}
			r.hueco(60.5F, 50.5F, 77, 77, 3.2F);
			r.resultado(155, 89, 26, r.hueco(HECHO).hasItem());
			if (!hayMuebles(r)) {
				r.aviso(99, 89, 70, "Aquí aparecen", "los muebles");
				return;
			}
			String elegido = Marca.leer(r.pantalla.getTitle()).get("elegido");
			for (Slot s : r.suyos()) {
				if (deLista(s) && s.hasItem()) {
					r.opcion(s.x - 1, s.y - 1, 18, 18, (s.index % 9 - 4 + "/" + s.index / 9).equals(elegido) ? 2 : r.senalado() == s ? 1 : 0);
				}
			}
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == HECHO ? 26 : 0;
		}

		@Override
		boolean propia(Recipiente r, Slot s) {
			return true;
		}

		@Override
		boolean oculta(Recipiente r, Slot s) {
			return deLista(s) && !s.hasItem();
		}
	},
	CREATIVO("creative_inventory/tab_items", Tinte.AZUL, null, Creativo.CONTENIDO - 40, Creativo.BAJA) {
		@Override
		Tinte cabecera(Recipiente r) {
			return Creativo.color(Creativo.elegida(r));
		}

		@Override
		void adornar(Recipiente r, float desde, float hasta, float suelo) {
			Creativo.adornar(r, desde, hasta, suelo);
		}

		@Override
		String titulo(Recipiente r) {
			return Creativo.nombre(Creativo.elegida(r));
		}

		@Override
		ItemStack muestra(Recipiente r) {
			return Creativo.elegida(r).getIconItem();
		}

		@Override
		String frase(Recipiente r) {
			return Creativo.frase(r);
		}

		@Override
		int reserva(Recipiente r) {
			return Creativo.reserva(r);
		}

		@Override
		boolean delJugador(Recipiente r, Slot s, int sitio) {
			return Creativo.inventario(r) ? sitio >= 9 && sitio < Creativo.MANO : s.container instanceof Inventory;
		}

		@Override
		int lateral() {
			return Creativo.LATERAL;
		}

		@Override
		boolean centrada() {
			return true;
		}

		@Override
		boolean rotulada() {
			return false;
		}

		@Override
		float corte(Recipiente r, float y) {
			return r.mio() - (Creativo.inventario(r) ? 5.5F : 6.5F);
		}

		@Override
		void ordenar(Recipiente r) {
			Creativo.ordenar(r);
		}

		@Override
		void pintar(Recipiente r) {
			Creativo.pintar(r);
		}

		@Override
		boolean propia(Recipiente r, Slot s) {
			return Creativo.nada(r) || Creativo.inventario(r) && s == r.hueco(Creativo.ELIMINAR);
		}

		@Override
		boolean tapa(String ruta) {
			return ruta.startsWith("textures/gui/container/creative_inventory/tab_");
		}

		@Override
		boolean calla(Recipiente r, Component texto) {
			return texto == Creativo.elegida(r).getDisplayName();
		}

		@Override
		boolean pieza(Recipiente r, GuiGraphicsExtractor g, String q, int x, int y, int w, int h) {
			if (q.startsWith("container/creative_inventory/scroller")) {
				Recipiente.mando(g, r.tinte, r.x0 + Creativo.BARRA, y, Creativo.GROSOR, h, !q.endsWith("_disabled"));
				return true;
			}
			return q.startsWith("container/creative_inventory/");
		}
	},
	OLLA("generic_54", "olla", Tinte.BRONCE, "olla", 17, 16) {
		/** Lo que el mod enseña en cada hueco del cofre: lo que se va cociendo, el plato hecho, el botón de las recetas, el fuego, el cuenco y el plato servido. */
		private static final int COCIENDO = 4, HECHO = 6, RECETAS = 18, FUEGO = 20, CUENCO = 23, SERVIDO = 25;

		@Override
		void ordenar(Recipiente r) {
			r.apartar(s -> true);
			for (int i = 0; i < 6; i++) {
				r.llevar(1 + i % 3 + i / 3 * 9, 8 + 18 * (i % 3), 28 + 18 * (i / 3));
			}
			r.llevar(COCIENDO, 64, 37);
			r.llevar(HECHO, 94, 37);
			r.llevar(FUEGO, 94, 60);
			r.llevar(CUENCO, 147, 63);
			r.llevar(SERVIDO, 147, 37);
		}

		/** El plato que sale de lo que hay dentro; vacío, si no sale ninguno, y null si el servidor no lo ha dicho (juego/VentanasDeMods.java). */
		private static String plato(Recipiente r) {
			Component c = r.hueco(COCIENDO).getItem().get(DataComponents.CUSTOM_NAME);
			String vale = c == null ? null : Marca.leer(c).get("plato");
			return vale == null ? null : vale.equals("1") ? c.getString() : "";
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
			String plato = plato(r);
			boolean sale = plato != null && !plato.isEmpty();
			if (parte > 0) {
				return (sale ? plato : "Cocinando") + ": " + Math.round(parte * 100) + " %";
			}
			if (espera(r)) {
				return "!Falta un cuenco para servirlo";
			}
			ItemStack servido = r.hueco(SERVIDO).getItem();
			if (!servido.isEmpty()) {
				return "Listo: " + servido.getHoverName().getString();
			}
			if (IntStream.of(1, 2, 3, 10, 11, 12).noneMatch(i -> r.hueco(i).hasItem())) {
				return "Añade hasta seis ingredientes";
			}
			return plato == null ? fuego(r) ? "!Esta combinación no tiene receta" : "!Sin calor: enciende fuego debajo" : !sale ? "!Esta combinación no tiene receta" : fuego(r) ? plato + ": 0 %" : "!Sin calor: enciende fuego debajo";
		}

		@Override
		void pintar(Recipiente r) {
			Tinte t = r.tinte;
			float parte = parte(r);
			boolean fuego = fuego(r), falta = espera(r), servido = r.hueco(SERVIDO).hasItem();
			r.centrado("gruesa_13", "Ingredientes", 34.5F, 22.5F, 54, t.rotulo);
			r.centrado("gruesa_13", "Plato", 155, 22.5F, 30, t.rotulo);
			r.flecha(63.6F, 39.3F, 17, 11.4F, parte);
			r.flecha(123.4F, 39.3F, 17, 11.4F, servido ? 1 : 0);
			// La olla sobre su fuego, y en la boca, el vapor.
			r.p.imagenDe("escena/brillo", r.u(80, true), r.u(53, false), 88, 46, fuego ? ARGB.color(90, 0xFF9A3C) : 0x60000000);
			if (parte > 0) {
				double ahora = System.currentTimeMillis() % 2400 / 2400D;
				r.p.alfa = .35F + .2F * (float) Math.sin(ahora * 2 * Math.PI);
				r.dibujo("vapor", 90, 16.5F - .8F * (float) Math.sin(ahora * 2 * Math.PI), 24, 12, BLANCO);
				r.p.alfa = 1;
			}
			r.dibujo("olla", 82, 26.5F, 40, 34, BLANCO);
			if (fuego) {
				r.dibujo("olla_calor", 82, 26.5F, 40, 34, ARGB.color(130, BLANCO));
			}
			r.llama(95, 61.5F, 14, fuego ? 1 : 0);
			if (r.hueco(HECHO).hasItem()) {
				r.casilla(93, 36, 0xFFA3ABC8, 0x90FFFFFF);
			}
			r.resultado(155, 45, 26, servido);
			if (falta) {
				r.p.imagenDe("escena/brillo", r.u(137, true), r.u(53, false), 72, ARGB.color(130, ORO));
			}
			r.casilla(146, 62, t.casilla, falta ? ORO : ARGB.color(Recipiente.FILO, t.contorno));
			if (!r.hueco(CUENCO).hasItem()) {
				r.dibujo("cuenco", 147, 63, 16, 16, ARGB.color(falta ? 255 : FANTASMA, BLANCO));
			}
			r.aLaDerecha("gruesa_13", "Cuenco", 142, 73.3F, falta ? ORO : t.rotulo);
		}

		@Override
		float lado(Recipiente r, Slot s) {
			return s.index == SERVIDO ? 26 : 0;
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
			return expuesto(r, 3, "Está llena");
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
			return expuesto(r, 6, "Está llena");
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
	/** Lo que se ha dejado en el buzón de una persona. */
	CORREO("generic_54", "correo", Tinte.CARTON, "buzon", 17, 8) {
		@Override
		void ordenar(Recipiente r) {
			r.apartar(s -> this.propia(r, s));
		}

		/** Quien llega desde su lista lo recoge; los demás lo dejan. */
		@Override
		String frase(Recipiente r) {
			boolean nada = puestos(r) == 0;
			return r.hueco(VOLVER).hasItem() ? nada ? "Ya lo has recogido" : "Recoge lo que te ha dejado" : nada ? "Introduce lo que quieras dejarle" : expuesto(r, 6, "Está lleno");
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

		private static long personas(Recipiente r) {
			return r.suyos().stream().filter(s -> s.index < 27 && s.hasItem()).count();
		}

		@Override
		String frase(Recipiente r) {
			long n = personas(r);
			return n == 0 ? "Nadie te ha dejado nada" : n == 1 ? "Tienes correo de 1 persona" : "Tienes correo de " + n + " personas";
		}

		@Override
		void pintar(Recipiente r) {
			r.hueco(5, 15, 166, 58, 4);
			if (personas(r) == 0) {
				r.aviso(88, 44, 150, "Aquí aparece quién", "te ha dejado objetos");
			}
		}

		/** Es una lista, no un sitio en el que guardar: los huecos sin nadie no se dibujan. */
		@Override
		boolean propia(Recipiente r, Slot s) {
			return s.index >= 27 || !s.hasItem();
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
	CUBO("generic_54", "cubo", Tinte.AZUL, "papelera", 4, 8) {
		@Override
		void ordenar(Recipiente r) {
			for (int i = 0; i < 9; i++) {
				r.llevar(i, 8 + 18 * i, 15);
			}
		}

		@Override
		String frase(Recipiente r) {
			String pocos = pocos(r.suyos());
			return pocos == null ? libres(r.suyos()) : pocos;
		}

		@Override
		void pintar(Recipiente r) {
			r.caja(5.5F, 4, 165, 29.25F, 4, 0xFF9A3E4D, 0xFF7E2D3C, false);
			r.borde(5.5F, 4, 165, 29.25F, 4, .5F, 0xFFFF9AA6);
			r.centrado("gruesa_13", "Esta fila se borra para siempre al llenarse el cubo", 88, 11.3F, 161, 0xFFFFE3E6);
			for (Slot s : r.suyos()) {
				if (s.index < 9) {
					r.casilla(s.x - 1, s.y - 1, 0xFFB9717C, 0x90FFD5DA);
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
	/** Cuando la receta elegida en el libro se ve sobre las casillas. */
	private static final String FALTA_ALGO = "!Te falta lo señalado en rojo";
	/** En el inventario: después va el rango del jugador, en su color ({@link Recipiente}). */
	static final String RANGO = "Rango: ", SIN_RANGO = "Aún no tienes rango";
	/** Con cuántos huecos libres se avisa. */
	private static final int POCOS = 3;
	/** Lo que se ve, de 0 a 255, el dibujo de lo que va en una casilla vacía. */
	private static final int FANTASMA = 200;
	/** Cuánto van a la derecha, respecto a los de Minecraft, las casillas y la flecha de los hornos: así quedan en el centro. */
	private static final int CORRE_HORNO = 13;
	/** Las que Minecraft no titula con el nombre de su bloque, sino con lo que hacen: «Reparar y renombrar». */
	private static final Map<String, String> BLOQUES = Map.of("container.crafting", "crafting_table", "container.repair", "anvil", "container.upgrade", "smithing_table", "container.grindstone_title", "grindstone", "container.enchant", "enchanting_table");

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
			case CrafterScreen x -> FABRICADOR;
			case AnvilScreen x -> YUNQUE;
			case SmithingScreen x -> HERRERIA;
			case GrindstoneScreen x -> AFILADORA;
			case StonecutterScreen x -> CORTAPIEDRAS;
			case LoomScreen x -> TELAR;
			case CartographyTableScreen x -> CARTOGRAFIA;
			case BrewingStandScreen x -> POCIONES;
			case EnchantmentScreen x -> ENCANTAR;
			case MerchantScreen x -> ALDEANO;
			case HorseInventoryScreen x -> MONTURA;
			case NautilusInventoryScreen x -> NAUTILO;
			case BeaconScreen x -> FARO;
			case CreativeModeInventoryScreen x -> CREATIVO;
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
				return e;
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

	/** El de la cabecera, si no es el de la ventana. */
	Tinte cabecera(Recipiente r) {
		return r.tinte;
	}

	/** Lo que se dibuja en la cabecera, entre las letras y el borde, sobre el suelo del paisaje. En unidades del pintor. */
	void adornar(Recipiente r, float desde, float hasta, float suelo) {
	}

	String figura(Recipiente r) {
		return this.figura;
	}

	String titulo(Recipiente r) {
		if (this.mod != null) {
			return trozo(r.pantalla, this == CARPINTERIA ? "mueble_bajo" : "mueble");
		}
		Component suyo = r.pantalla.getTitle();
		String bloque = suyo.getContents() instanceof TranslatableContents t ? BLOQUES.get(t.getKey()) : null;
		return bloque == null ? suyo.getString() : I18n.get("block.minecraft." + bloque);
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

	/** Si esa casilla es de «Tu inventario». @param sitio el que ocupa en la lista de la ventana */
	boolean delJugador(Recipiente r, Slot s, int sitio) {
		return s.container instanceof Inventory && s.getContainerSlot() < 36;
	}

	/** Cuánto se corre hacia la derecha la lista para elegir. */
	int correLista(Recipiente r) {
		return 0;
	}

	/** Y la flecha. */
	int correFlecha() {
		return 0;
	}

	/** Cuánto se corren hacia la derecha las casillas del jugador. */
	int lateral() {
		return 0;
	}

	/** Si va en el centro de la pantalla, porque lo del jugador no está siempre a la misma altura de la ventana. */
	boolean centrada() {
		return false;
	}

	/** Los fondos del juego que no se ven. */
	boolean tapa(String ruta) {
		return ruta.equals("textures/gui/container/" + this.dibujo + ".png");
	}

	/** El objeto que va en la cabecera en lugar de la figura, o null. */
	ItemStack muestra(Recipiente r) {
		return null;
	}

	/** Lo que ocupa a la derecha de la cabecera lo que lleve además del botón de las recetas, en puntos. */
	int reserva(Recipiente r) {
		return 0;
	}

	/** Los rótulos del juego que sobran. */
	boolean calla(Recipiente r, Component texto) {
		return texto == Recipiente.juego().player.getInventory().getDisplayName();
	}

	/** Las piezas del juego que aquí ya están dibujadas. */
	boolean calla(String pieza) {
		return pieza.startsWith("container/" + this.dibujo + "/");
	}

	/** Las piezas que el juego va poniendo encima del fondo. @return si no hay que dibujar la suya */
	boolean pieza(Recipiente r, GuiGraphicsExtractor g, String q, int x, int y, int w, int h) {
		return this.calla(q);
	}

	/** Qué recetas abre el botón de la cabecera, si la ventana no trae ya uno (Recetario.abrir). */
	String recetas() {
		return null;
	}

	/** Lo que se dibuja en el botón de la cabecera: nombre de textures/gui/recipiente. */
	String signo() {
		return "libro";
	}

	/** Lo que sobresale el marco por la izquierda, además del borde de siempre. */
	int sobra() {
		return 0;
	}

	/** Desde dónde va la parte de «Tu inventario», si a su izquierda hay una lista que ocupa todo el alto. */
	float corteDesde() {
		return -100;
	}

	// ---- Lo que comparten varias ----

	/** Dónde empieza y acaba el recuadro de la montura: entre sus dos casillas y la carga, o hasta el borde si no lleva. */
	static int[] recuadro(Recipiente r, boolean carga) {
		return new int[]{r.suyos().stream().anyMatch(s -> s.index < 2 && s.isActive()) ? 26 : 8, carga ? 78 : 168};
	}

	private static void establo(Recipiente r) {
		Tinte t = r.tinte;
		int[] m = recuadro(r, r.suyos().size() > 2);
		float x = m[0] - .5F, w = m[1] - m[0] + 1;
		r.caja(x, 17.5F, w, 53, 3.2F, ARGB.srgbLerp(.10F, t.cabecera, 0xFFFFFFFF), ARGB.srgbLerp(.35F, t.cabecera2, t.pie2), false);
		r.p.imagenDe("escena/brillo", r.u(x + w / 2 - 42, true), r.u(13, false), 168, 122, ARGB.color(120, t.cielo));
		r.p.imagenDe("escena/brillo", r.u(x + w / 2 - 22, true), r.u(59, false), 88, 20, 0xA0000000);
		r.borde(x, 17.5F, w, 53, 3.2F, .5F, ARGB.color(130, t.contorno));
	}

	private static String montar(Recipiente r) {
		List<Slot> carga = r.suyos().stream().filter(s -> s.index > 1).toList();
		Slot silla = r.hueco(0), armadura = r.hueco(1);
		return !carga.isEmpty() ? libres(carga) : silla.isActive() && !silla.hasItem() ? "Ponle una silla para montar" : ((Recipiente.Jinete) r.pantalla).calvoscraft$montura() instanceof AbstractChestedHorse ? "Ponle un cofre para guardar objetos" : armadura.isActive() && !armadura.hasItem() ? "Puedes ponerle una armadura" : "Lista para montar";
	}

	/** Las piezas de una lista para elegir: cada opción y, si no caben, el mando de su barra. */
	private static boolean lista(Recipiente r, GuiGraphicsExtractor g, String q, int x, int y, int w, int h) {
		if (q.contains("/scroller")) {
			if (!q.endsWith("_disabled")) {
				// Dos puntos a la izquierda de donde se pulsa: así la barra queda a la misma distancia de la lista que del borde.
				Recipiente.mando(g, r.tinte, x - 2, y, w, h, true);
			}
			return true;
		}
		if (q.contains("/recipe") || q.contains("/pattern")) {
			Recipiente.opcion(g, r.tinte, x, y, w, h, q.endsWith("_selected") ? 2 : q.endsWith("_highlighted") ? 1 : 0);
			return true;
		}
		return false;
	}

	/** El dibujo que el servidor ha puesto en esa casilla. */
	private static String modelo(Slot s) {
		Identifier m = s.getItem().get(DataComponents.ITEM_MODEL);
		return m == null ? "" : m.getPath();
	}

	private static long puestos(Recipiente r) {
		return r.suyos().stream().filter(s -> s.x >= 0 && s.index != VOLVER && s.hasItem()).count();
	}

	private static String expuesto(Recipiente r, int sitios, String lleno) {
		long n = sitios - puestos(r);
		return n == sitios ? "Caben " + sitios + " objetos" : n == 0 ? lleno : quedan(n);
	}

	private static String quedan(long n) {
		return n == 1 ? "Queda 1 hueco libre" : "Quedan " + n + " huecos libres";
	}

	/** La balda de madera sobre la que se apoyan tres casillas. */
	private static void tabla(Recipiente r, float y) {
		r.caja(54, y + 2, 68, 5, 1.5F, 0x46000000);
		r.caja(54, y, 68, 4.5F, 1.2F, 0xFFC98F55, 0xFF93602F, false);
		r.caja(54.5F, y + .25F, 67, .75F, .3F, 0x80FFE3B8);
	}

	static String libres(List<Slot> l) {
		long n = l.stream().filter(s -> !s.hasItem()).count();
		return n == 0 ? "Está lleno" : n == l.size() ? "Está vacío · " + n + " huecos" : quedan(n);
	}

	/** El aviso de que casi no queda sitio, o null. */
	private static String pocos(List<Slot> l) {
		long n = l.stream().filter(s -> !s.hasItem()).count();
		return n > POCOS ? null : n == 0 ? "!No queda ningún hueco libre" : n == 1 ? "!Solo queda 1 hueco libre" : "!Solo quedan " + n + " huecos libres";
	}

	private static String fundir(Recipiente r) {
		AbstractFurnaceMenu m = (AbstractFurnaceMenu) r.pantalla.getMenu();
		ItemStack dentro = r.hueco(0).getItem(), hecho = r.hueco(2).getItem();
		if (m.getBurnProgress() > 0 && !dentro.isEmpty()) {
			return dentro.getHoverName().getString() + ": " + Math.round(m.getBurnProgress() * 100) + " %";
		}
		if (!dentro.isEmpty() && !m.isLit() && !r.hueco(1).hasItem()) {
			return "!Falta combustible, como carbón";
		}
		return !hecho.isEmpty() ? "Listo: " + hecho.getHoverName().getString() : Libro.marcada(r.pantalla) ? FALTA_ALGO : dentro.isEmpty() ? r.estacion == AHUMADOR ? "Añade un alimento y combustible" : "Añade un material y combustible" : r.estacion == AHUMADOR ? "!No se puede cocinar aquí" : "!No se puede fundir aquí";
	}

	private static void hornear(Recipiente r) {
		r.llevar(0, 56 + CORRE_HORNO, 17);
		r.llevar(1, 56 + CORRE_HORNO, 53);
		r.llevar(2, 116 + CORRE_HORNO, 35);
	}

	private static void horno(Recipiente r) {
		AbstractFurnaceMenu m = (AbstractFurnaceMenu) r.pantalla.getMenu();
		r.resultado(124 + CORRE_HORNO, 43, 26, r.hueco(2).hasItem());
		r.flecha(79 + CORRE_HORNO, 35, 24, 16, m.getBurnProgress());
		r.llama(56.5F + CORRE_HORNO, 36, 14, m.isLit() ? Math.max(.12F, m.getLitProgress()) : 0);
		r.nombre(r.estacion == AHUMADOR ? "Alimento" : "Material", 0, false);
		r.nombre("Combustible", 1, false);
	}
}
