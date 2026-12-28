package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.item.component.ItemLore;

/** El menú de Ivy: un cofre cuyos objetos son botones. Funciona con Minecraft sin mods. */
public final class MenuIvy {
	private static final int ESPERA_CURA = 5 * 60 * 20;
	private static final Map<UUID, Integer> CURA = new HashMap<>();
	private static final Map<Item, String> NOMBRES = Map.of(
		Items.BREAD, "pan", Items.IRON_INGOT, "hierro", Items.EXPERIENCE_BOTTLE, "frascos de experiencia", Items.GOLD_INGOT, "oro", Items.GOLDEN_CARROT, "zanahorias doradas",
		Items.DIAMOND, "diamantes", Items.NETHERITE_SCRAP, "restos de netherita"
	);

	private MenuIvy() {
	}

	public static void abrir(ServerPlayer j) {
		j.openMenu(new SimpleMenuProvider((id, inventario, quien) -> new Botones(id, inventario, (ServerPlayer) quien), Component.translatableWithFallback("calvoscraft.menu_ivy", "").withColor(0xFFFFFF).append(Texto.de("&d&lIvy &7· &e" + Parcelas.cuenta(j.getUUID()).monedas + " monedas"))));
	}

	private static ItemStack icono(Item item, String nombre, String... lineas) {
		ItemStack i = new ItemStack(item);
		i.set(DataComponents.ITEM_NAME, Texto.de(nombre));
		i.set(DataComponents.LORE, new ItemLore(Arrays.stream(lineas).<Component>map(Texto::de).toList()));
		return i;
	}

	private static final class Botones extends ChestMenu {
		private final Map<Integer, Consumer<ServerPlayer>> acciones = new HashMap<>();

		Botones(int id, Inventory inventario, ServerPlayer j) {
			super(MenuType.GENERIC_9x5, id, inventario, new SimpleContainer(45), 5);
			UUID quien = j.getUUID();
			Parcelas.Cuenta c = Parcelas.cuenta(quien);
			boolean hay = Economia.pendiente(quien);
			int dia = Economia.diaDeRacha(quien);
			this.getContainer().setItem(8, icono(Items.SUNFLOWER, "&e&l" + c.monedas + " monedas", "&7Tiradas gratis: &d" + c.fichas, "&7Mejor racha: &f" + c.mejorRacha + " días"));
			// La semana de regalos: verde lo cobrado, cofre el de hoy, gris lo que viene.
			int primero = dia - (dia - 1) % 7;
			for (int i = 0; i < 7; i++) {
				int d = primero + i;
				String[] lineas = premios(Economia.regalo(d));
				if (d < dia || d == dia && !hay) {
					this.getContainer().setItem(11 + i, icono(Items.STAINED_GLASS_PANE.pick(DyeColor.LIME), "&a✔ Día " + d, lineas));
				} else if (d == dia) {
					ItemStack cofre = icono(Items.CHEST, "&6&lDía " + d + ": ¡recoger!", lineas);
					cofre.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
					this.boton(11 + i, cofre, Economia::recoger);
				} else {
					this.getContainer().setItem(11 + i, icono(i == 6 ? Items.DIAMOND : Items.STAINED_GLASS_PANE.pick(DyeColor.GRAY), "&7Día " + d, lineas));
				}
			}
			Plano.Tamano falta = Parcelas.siguiente(quien);
			this.boton(
				27,
				icono(Items.GRASS_BLOCK, "&a&lMis parcelas", falta == null ? "&7Ya tienes las tres" : falta.precio == 0 ? "&7La primera es gratis" : "&7Siguiente: &f" + falta.nombre + " &7por &e" + falta.precio),
				Ventanas::parcelas
			);
			this.boton(29, icono(Items.GOLD_BLOCK, "&6&lCalvomática", "&7Gorros, auras y sorpresas."), Ventanas::calvomatica);
			this.boton(31, icono(Items.GOLDEN_APPLE, "&c&lCúrame", "&7Vida y hambre a tope.", "&8En la ciudad, cada 5 minutos"), MenuIvy::curar);
			this.boton(33, icono(Items.ENDER_PEARL, "&d&lMundo salvaje", "&7Un sitio al azar. Hay PvP."), Salvaje::viajar);
			this.boton(35, icono(Items.IRON_SWORD, "&6&lCazacalvas", "&7Quién ha dejado sin pelo a más gente."), Comandos::calvas);
		}

		private static String[] premios(Economia.Regalo r) {
			List<String> l = new ArrayList<>();
			l.add(Economia.resumen(r));
			r.objetos().forEach(i -> l.add("&f" + i.getCount() + " × " + NOMBRES.getOrDefault(i.getItem(), "?")));
			return l.toArray(String[]::new);
		}

		private void boton(int hueco, ItemStack icono, Consumer<ServerPlayer> accion) {
			this.getContainer().setItem(hueco, icono);
			this.acciones.put(hueco, accion);
		}

		/** Nada se puede coger ni meter: todo clic es un botón o no es nada. */
		@Override
		public void clicked(int hueco, int raton, ContainerInput tipo, Player quien) {
			Consumer<ServerPlayer> accion = this.acciones.get(hueco);
			if (accion != null && tipo == ContainerInput.PICKUP && quien instanceof ServerPlayer j) {
				j.closeContainer();
				accion.accept(j);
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
		j.sendSystemMessage(Texto.de("&d&lIvy &8» &f" + frase));
	}

	private static void curar(ServerPlayer j) {
		int ahora = CalvosCraft.servidor().getTickCount();
		int falta = CURA.getOrDefault(j.getUUID(), 0) - ahora;
		if (!Proteccion.ciudad(j)) {
			ivy(j, "ven a la ciudad y te curo, que yo de ahí fuera paso");
		} else if (Combate.enCombate(j)) {
			ivy(j, "en mitad de una pelea no, eh. gánala tú");
		} else if (falta > 0) {
			ivy(j, "acabo de curarte. en " + (falta / 1200 + 1) + " min te vuelvo a atender");
		} else {
			CURA.put(j.getUUID(), ahora + ESPERA_CURA);
			j.setHealth(j.getMaxHealth());
			j.getFoodData().setFoodLevel(20);
			j.getFoodData().setSaturation(10);
			j.clearFire();
			j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.4F);
			ivy(j, "listo, como nuevo. el pelo no te lo puedo arreglar");
		}
	}
}
