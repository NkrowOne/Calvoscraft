package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Plano;
import java.time.LocalDate;
import java.time.ZoneId;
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
import net.minecraft.util.Prediction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/** El menú de Ivy: un cofre cuyos objetos son botones. Funciona con Minecraft sin mods. */
public final class MenuIvy {
	private static final int ESPERA_CURA = 5 * 60 * 20;
	private static final Map<UUID, Integer> CURA = new HashMap<>();
	private static final ZoneId ZONA = ZoneId.of("Europe/Madrid");

	private MenuIvy() {
	}

	public static void abrir(ServerPlayer j) {
		j.openMenu(new SimpleMenuProvider((id, inventario, quien) -> new Botones(id, inventario, (ServerPlayer) quien), Texto.de("&5&lIvy &8· qué necesitas?")));
	}

	private static long hoy() {
		return LocalDate.now(ZONA).toEpochDay();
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
			super(MenuType.GENERIC_9x3, id, inventario, new SimpleContainer(27), 3);
			Plano.Parcela p = Parcelas.de(j.getUUID());
			this.boton(10, icono(Items.GOLDEN_APPLE, "&c&lCúrame", "&7Vida y hambre a tope.", "&8Solo en la ciudad, cada 5 minutos"), MenuIvy::curar);
			boolean hay = Parcelas.regaloPendiente(j.getUUID(), hoy());
			this.boton(11, icono(hay ? Items.CHEST : Items.MINECART, hay ? "&6&lRegalo de hoy" : "&7Regalo recogido", hay ? "&7Mejora si vienes días seguidos." : "&7Vuelve mañana."), MenuIvy::regalo);
			this.boton(
				13,
				p == null
					? icono(Items.GRASS_BLOCK, "&a&lConseguir parcela", "&7Gratis, 32×32 y protegida.", "&7Quedan &f" + Parcelas.libres())
					: icono(Items.OAK_DOOR, "&a&lIr a mi parcela", "&7La número &f" + p.id()),
				Comandos::miParcela
			);
			this.boton(14, icono(Items.ENDER_PEARL, "&d&lMundo salvaje", "&7Un sitio al azar. Hay PvP."), Salvaje::viajar);
			this.boton(15, icono(Items.IRON_SWORD, "&6&lCazacalvas", "&7Quién ha dejado sin pelo a más gente."), Comandos::calvas);
			this.boton(16, icono(Items.DIAMOND, "&9&lDiscord", "&fdiscord.gg/Calvos"), x -> x.sendSystemMessage(Texto.aviso("&fEntra a ").append(Texto.enlace("&9&ndiscord.gg/Calvos", CalvosEnlaces.DISCORD))));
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

	private static void ivy(ServerPlayer j, String frase) {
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

	private static void regalo(ServerPlayer j) {
		long hoy = hoy();
		if (!Parcelas.regaloPendiente(j.getUUID(), hoy)) {
			ivy(j, "ya has pillado el de hoy, no te flipes");
			return;
		}
		int dias = Parcelas.recogerRegalo(j.getUUID(), hoy);
		int nivel = Math.min(dias, 7);
		List<ItemStack> premio = nivel == 7
			? List.of(new ItemStack(Items.DIAMOND, 3), new ItemStack(Items.GOLDEN_APPLE, 2), new ItemStack(Items.EXPERIENCE_BOTTLE, 16))
			: List.of(new ItemStack(Items.IRON_INGOT, 3 + nivel), new ItemStack(Items.BREAD, 8), new ItemStack(Items.EXPERIENCE_BOTTLE, nivel * 2));
		for (ItemStack i : premio) {
			j.getInventory().placeItemBackInInventory(i, Prediction.SERVER_ONLY);
		}
		ivy(j, "toma, día " + dias + " seguido" + (nivel < 7 ? ". al séptimo caen diamantes" : ". máquina, +1000 aura"));
	}
}
