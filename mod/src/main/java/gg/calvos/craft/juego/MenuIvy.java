package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.phys.Vec3;

/**
 * El menú de Ivy: un cofre cuyos objetos son botones, así que funciona con Minecraft sin mods.
 * Con los gráficos del servidor el cofre se tapa con un dibujo (herramientas/generar_menu_ivy.py); sin ellos se ven iconos normales.
 */
public final class MenuIvy {
	private static final int ESPERA_CURA = 5 * 60 * 20;
	/** A esta distancia de donde se abrió, Ivy deja de atender. */
	private static final double LEJOS = 6;
	private static final int BORDE_TITULO = 8;

	private static final Map<UUID, Integer> CURA = new HashMap<>();
	/** Donde cae el ratón al abrir el menú: ahí no sale la descripción, que taparía medio menú nada más verlo. */
	private static final int RATON = 49;
	private static final JsonObject DIBUJO = Boceto.json("menu_ivy.json");
	private static final Map<Item, String> NOMBRES = Map.of(
		Items.BREAD, "pan", Items.IRON_INGOT, "hierro", Items.EXPERIENCE_BOTTLE, "frascos de experiencia", Items.GOLD_INGOT, "oro", Items.GOLDEN_CARROT, "zanahorias doradas",
		Items.DIAMOND, "diamantes", Items.NETHERITE_SCRAP, "restos de netherita"
	);

	private MenuIvy() {
	}

	public static void abrir(ServerPlayer j) {
		j.openMenu(new SimpleMenuProvider((id, inventario, quien) -> new Botones(id, inventario, j), titulo(j, saludo(j))));
	}

	private static String saludo(ServerPlayer j) {
		UUID id = j.getUUID();
		if (Economia.pendiente(id)) {
			return "¡Tengo algo para ti!";
		}
		if (!Encargos.cobrado(id) && Encargos.llevo(j) >= Encargos.hoy().cuanto()) {
			return "¡Encargo hecho! Cóbralo aquí.";
		}
		int racha = Parcelas.cuenta(id).racha;
		return racha >= 3 ? racha + " días seguidos. ¡Sigue así!" : "¿En qué te ayudo?";
	}

	// ---- Dibujo del fondo: va en el título, con letras propias colocadas a mano ----

	private static MutableComponent pieza(String texto) {
		return Component.literal(texto).withStyle(s -> s.withFont(letra("menu")).withColor(0xFFFFFF));
	}

	private static FontDescription letra(String nombre) {
		return new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, nombre));
	}

	/** Espacio en blanco de n píxeles, también hacia atrás. */
	private static String mover(int n) {
		StringBuilder s = new StringBuilder();
		for (int i = 0; i < 9; i++) {
			if ((Math.abs(n) >> i & 1) == 1) {
				s.append((char) ((n >= 0 ? 0xE100 : 0xE110) + i));
			}
		}
		return s.toString();
	}

	private static double ancho(String texto, double alto) {
		JsonObject anchos = DIBUJO.getAsJsonObject("anchos");
		return texto.chars().mapToObj(Character::toString).mapToDouble(c -> anchos.has(c) ? anchos.get(c).getAsInt() : 500).sum() * alto / 1000;
	}

	/** Escribe a partir de x y vuelve al principio del título. */
	private static MutableComponent escribir(String fuente, double alto, double x, String texto, int color) {
		int ida = (int) Math.round(x) - BORDE_TITULO;
		int vuelta = -ida - (int) Math.round(ancho(texto, alto));
		return Component.literal(mover(ida) + texto + mover(vuelta)).withStyle(s -> s.withFont(letra(fuente)).withColor(color));
	}

	private static Component titulo(ServerPlayer j, String frase) {
		UUID id = j.getUUID();
		String monedas = String.valueOf(Parcelas.cuenta(id).monedas);
		if (!PaqueteRecursos.tiene(j)) {
			return Texto.de("&5&lIvy &8· &0" + monedas + " monedas");
		}
		Encargos.Encargo e = Encargos.hoy();
		int llevo = Encargos.cobrado(id) ? e.cuanto() : Encargos.llevo(j);
		String cuenta = Encargos.cobrado(id) ? "Cobrado" : llevo >= e.cuanto() ? "¡Listo!" : llevo + "/" + e.cuanto();
		return Component.empty()
			.append(pieza(DIBUJO.get("fondo").getAsString()))
			.append(pieza(DIBUJO.get(Economia.pendiente(id) ? "recoger" : "vuelve").getAsString()))
			.append(pieza(DIBUJO.getAsJsonArray("progreso").get(llevo * 10 / e.cuanto()).getAsString()))
			.append(escribir("monedas", 8, 134 + (36 - ancho(monedas, 8)) / 2, monedas, 0xFFFFFF))
			.append(escribir("frase", 8, 45, frase, 0xDDD3FF))
			.append(escribir("cuenta", 6.4, 40 - ancho(cuenta, 6.4) / 2, cuenta, llevo >= e.cuanto() ? 0x7FE09A : 0xA5B4D4));
	}

	// ---- Botones ----

	private static ItemStack icono(Item item, String nombre, String... lineas) {
		ItemStack i = new ItemStack(item);
		i.set(DataComponents.ITEM_NAME, Texto.de(nombre));
		i.set(DataComponents.LORE, new ItemLore(Arrays.stream(lineas).<Component>map(l -> Texto.de(l).withStyle(s -> s.withItalic(false))).toList()));
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		return i;
	}

	private static ItemStack con(ItemStack i, String modelo) {
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, modelo));
		return i;
	}

	private static final class Botones extends ChestMenu {
		private final Map<Integer, Consumer<ServerPlayer>> acciones = new HashMap<>();
		private final ServerPlayer jugador;
		private final Vec3 sitio;
		private boolean dibujado;

		Botones(int id, Inventory inventario, ServerPlayer j) {
			super(MenuType.GENERIC_9x6, id, inventario, new SimpleContainer(54), 6);
			this.jugador = j;
			this.sitio = j.position();
			this.colocar();
		}

		private void colocar() {
			ServerPlayer j = this.jugador;
			UUID quien = j.getUUID();
			this.dibujado = PaqueteRecursos.tiene(j);
			this.acciones.clear();
			this.getContainer().clearContent();
			this.semana();
			boolean pendiente = Economia.pendiente(quien);
			if (pendiente) {
				this.boton(19, 7, 1, icono(Items.CHEST, "&6&lRecoger el regalo de hoy"), x -> this.contestar(Economia::recoger));
			}
			Encargos.Encargo e = Encargos.hoy();
			boolean cobrado = Encargos.cobrado(quien);
			this.boton(
				27, 3, 2,
				icono(
					Items.WRITABLE_BOOK, "&6&lEncargo del día", "&f" + e.que(), "&7Paga: &e" + Encargos.PAGA + " monedas",
					cobrado ? "&aHecho y cobrado" : "&7Llevas &f" + Encargos.llevo(j) + "&7 de &f" + e.cuanto() + e.unidad()
				),
				x -> this.contestar(Encargos::cobrar)
			);
			Plano.Tamano falta = Parcelas.siguiente(quien);
			this.boton(
				30, 3, 2,
				icono(
					Items.GRASS_BLOCK, "&a&lTus parcelas",
					falta == null ? "&7Ya tienes las tres" : falta.precio == 0 ? "&7La primera es gratis" : "&7Siguiente: &f" + falta.nombre + "&7, &e" + falta.precio + " monedas"
				),
				x -> this.irse(Ventanas::parcelas)
			);
			this.boton(33, 3, 2, icono(Items.GOLDEN_APPLE, "&c&lCúrame", "&7Recupera vida y hambre", "&7Cada 5 minutos"), x -> this.contestar(MenuIvy::curar));
			this.boton(45, 3, 1, icono(Items.ENDER_PEARL, "&b&lMundo salvaje", "&7Un sitio al azar para explorar", "&cHay PvP"), x -> this.irse(Salvaje::viajar));
			this.boton(48, 3, 1, icono(Items.IRON_SWORD, "&6&lCazacalvas", "&7Quién ha dejado sin pelo a más gente"), x -> this.irse(Ventanas::calvas));
			this.boton(51, 3, 1, icono(Items.BOOK, "&d&lAyuda", "&7Todo lo que puedes hacer"), x -> this.irse(Ventanas::ayuda));
		}

		/** La semana de regalos: lo cobrado, el de hoy y lo que viene. */
		private void semana() {
			UUID quien = this.jugador.getUUID();
			boolean hay = Economia.pendiente(quien);
			int dia = Economia.diaDeRacha(quien);
			int primero = dia - (dia - 1) % 7;
			for (int i = 0; i < 7; i++) {
				int d = primero + i;
				boolean hecho = d < dia || d == dia && !hay;
				boolean hoy = d == dia && hay;
				ItemStack caja = icono(
					hecho ? Items.STAINED_GLASS_PANE.pick(DyeColor.LIME) : hoy ? Items.CHEST : i == 6 ? Items.DIAMOND : Items.STAINED_GLASS_PANE.pick(DyeColor.GRAY),
					(hecho ? "&a✔ Día " : hoy ? "&6&lHoy, día " : "&fDía ") + d, premios(Economia.regalo(d))
				);
				this.getContainer().setItem(10 + i, this.dibujado ? con(caja, hecho ? "dia_hecho" : hoy ? "dia_hoy" : i == 6 ? "dia_gordo" : "dia_luego") : caja);
				if (hoy) {
					this.acciones.put(10 + i, x -> this.contestar(Economia::recoger));
				}
			}
		}

		private static String[] premios(Economia.Regalo r) {
			List<String> l = new ArrayList<>();
			l.add(Economia.resumen(r));
			r.objetos().forEach(i -> l.add("&f" + i.getCount() + " × " + NOMBRES.getOrDefault(i.getItem(), "?")));
			return l.toArray(String[]::new);
		}

		/** Botón de varias casillas. Con dibujo, todas responden y no tapan nada; sin él, el icono va solo en la del medio. */
		private void boton(int hueco, int ancho, int alto, ItemStack icono, Consumer<ServerPlayer> accion) {
			for (int f = 0; f < alto; f++) {
				for (int c = 0; c < ancho; c++) {
					boolean medio = f == 0 && c == ancho / 2;
					if (this.dibujado || medio) {
						int n = hueco + f * 9 + c;
						ItemStack puesto = this.dibujado ? con(icono.copy(), "nada") : icono;
						if (this.dibujado && n == RATON) {
							puesto.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, new LinkedHashSet<>()));
						}
						this.getContainer().setItem(n, puesto);
						this.acciones.put(n, accion);
					}
				}
			}
		}

		/** Hace algo sin cerrar el menú: Ivy contesta en su bocadillo. */
		private void contestar(Function<ServerPlayer, String> accion) {
			String frase = accion.apply(this.jugador);
			this.colocar();
			this.jugador.connection.send(new ClientboundOpenScreenPacket(this.containerId, this.getType(), titulo(this.jugador, frase)));
			this.sendAllDataToRemote();
			if (!this.dibujado) {
				ivy(this.jugador, frase);
			}
		}

		private void irse(Consumer<ServerPlayer> accion) {
			this.jugador.closeContainer();
			accion.accept(this.jugador);
		}

		@Override
		public boolean stillValid(Player quien) {
			return quien.position().distanceToSqr(this.sitio) < LEJOS * LEJOS;
		}

		/** Nada se puede coger ni meter: todo clic es un botón o no es nada. */
		@Override
		public void clicked(int hueco, int raton, ContainerInput tipo, Player quien) {
			Consumer<ServerPlayer> accion = this.acciones.get(hueco);
			if (accion != null && tipo == ContainerInput.PICKUP) {
				Vec3 p = this.jugador.position();
				this.jugador.connection.send(new ClientboundSoundPacket(SoundEvents.UI_BUTTON_CLICK, SoundSource.MASTER, p.x, p.y, p.z, 0.3F, 1.1F, 0));
				accion.accept(this.jugador);
			} else {
				this.sendAllDataToRemote();
			}
		}

		@Override
		public ItemStack quickMoveStack(Player quien, int hueco) {
			return ItemStack.EMPTY;
		}
	}

	static void ivy(ServerPlayer j, String frase) {
		j.sendSystemMessage(Texto.de("&d&lIvy &7» &f" + frase));
	}

	/** Ivy no atiende por el móvil: hay que ir a verla. */
	static void deLejos(ServerPlayer j) {
		var texto = Texto.de("&d&lIvy &7» &fTe atiendo en persona, en la plaza.");
		j.sendSystemMessage(Proteccion.ciudad(j) ? texto : texto.append(" ").append(Texto.boton("&e[Volver a la ciudad]", "/ciudad", "&7Cinco segundos sin moverte")));
	}

	private static String curar(ServerPlayer j) {
		int ahora = CalvosCraft.servidor().getTickCount();
		int falta = CURA.getOrDefault(j.getUUID(), 0) - ahora;
		if (falta > 0) {
			return "Ya te he curado. Vuelve en " + (falta / 1200 + 1) + " min.";
		}
		if (j.getHealth() >= j.getMaxHealth() && !j.getFoodData().needsFood()) {
			return "Tu salud ya está completa.";
		}
		CURA.put(j.getUUID(), ahora + ESPERA_CURA);
		j.setHealth(j.getMaxHealth());
		j.getFoodData().setFoodLevel(20);
		j.getFoodData().setSaturation(10);
		j.clearFire();
		j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.4F);
		return "Listo, ya estás recuperado.";
	}
}
