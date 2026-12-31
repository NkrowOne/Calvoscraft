package gg.calvos.craft.juego;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Lo que solo sirve a su dueño: las armas especiales ({@link Armas}) y los instrumentos y objetos del bazar ({@link Feria}). No lo pierde: al morir se queda en su inventario,
 * no se tira y solo se guarda en su baúl. Las armas no se rompen: al quedarse sin durabilidad dejan de servir hasta que se reparan.
 */
public final class Propio {
	/** Lo que lleva cada uno en cada casilla mientras el juego reparte lo demás de quien acaba de morir. */
	private static final Map<UUID, Map<Integer, ItemStack>> APARTADO = new HashMap<>();

	private Propio() {
	}

	/** Si es de los que tienen dueño, sea quien sea. */
	static boolean es(ItemStack i) {
		return !i.isEmpty() && (Armas.dueno(i) != null || Feria.es(i));
	}

	/** Si es suyo y vale. */
	public static boolean suyo(ServerPlayer j, ItemStack i) {
		return !i.isEmpty() && (Armas.suya(j.getUUID(), i) || Feria.suyo(j.getUUID(), i));
	}

	public static void registrar() {
		ServerPlayerEvents.AFTER_RESPAWN.register((antes, ahora, vivo) -> {
			if (!vivo) {
				devolver(antes, ahora);
			}
		});
		AttackEntityCallback.EVENT.register((j, nivel, mano, e, golpe) -> agotada(j, j.getItemInHand(mano)) ? InteractionResult.FAIL : InteractionResult.PASS);
		UseItemCallback.EVENT.register((j, nivel, mano) -> agotada(j, j.getItemInHand(mano)) ? InteractionResult.FAIL : InteractionResult.PASS);
		PlayerBlockBreakEvents.BEFORE.register((nivel, j, p, estado, b) -> !agotada(j, j.getMainHandItem()));
		UseBlockCallback.EVENT.register((j, nivel, mano, golpe) -> {
			ItemStack i = j.getItemInHand(mano);
			if (!(j instanceof ServerPlayer s) || !suyo(s, i)) {
				return InteractionResult.PASS;
			}
			var estado = nivel.getBlockState(golpe.getBlockPos());
			BlockEntity b = nivel.getBlockEntity(golpe.getBlockPos());
			boolean ajeno = b != null && !BuiltInRegistries.BLOCK.getKey(estado.getBlock()).getNamespace().equals("minecraft") && !(b instanceof MenuProvider);
			if (agotada(j, i) || estado.getBlock() instanceof DecoratedPotBlock || estado.getBlock() instanceof ShelfBlock || ajeno && !(j.isSecondaryUseActive())) {
				s.inventoryMenu.sendAllDataToRemote(); // Se lo quedaría.
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});
	}

	// --- Al morir ---------------------------------------------------------------------------------------------------

	/** Antes de que se cree la tumba. */
	public static void apartar(ServerPlayer j) {
		Inventory i = j.getInventory();
		Map<Integer, ItemStack> suyos = new HashMap<>();
		for (int n = 0; n < i.getContainerSize(); n++) {
			if (suyo(j, i.getItem(n))) {
				suyos.put(n, i.getItem(n));
				i.setItem(n, ItemStack.EMPTY);
			}
		}
		if (!suyos.isEmpty()) {
			APARTADO.put(j.getUUID(), suyos);
		}
	}

	/** Vuelve a su inventario, donde espera a que reaparezca, aunque se desconecte antes. */
	public static void reponer(ServerPlayer j) {
		Map<Integer, ItemStack> suyos = APARTADO.remove(j.getUUID());
		if (suyos != null) {
			suyos.forEach(j.getInventory()::setItem);
		}
	}

	private static void devolver(ServerPlayer antes, ServerPlayer ahora) {
		Inventory de = antes.getInventory(), a = ahora.getInventory();
		for (int n = 0; n < de.getContainerSize(); n++) {
			ItemStack i = de.getItem(n);
			if (!suyo(ahora, i) || a.contains(x -> ItemStack.matches(x, i))) {
				continue; // Lo segundo, si el mundo conserva el inventario.
			}
			if (Obra.activa(ahora) || Juegos.juega(ahora)) {
				Baul.recibir(ahora, List.of(i.copy()));
			} else {
				ItemStack otro = a.getItem(n); // La brújula de la tumba, que ya se le ha dado.
				a.setItem(n, i.copy());
				if (!otro.isEmpty()) {
					Baul.entregar(ahora, otro);
				}
			}
		}
	}

	// --- No sale de su dueño ------------------------------------------------------------------------------------------

	/** Lo que el juego iba a dejar en el suelo, porque no cabe o porque se ha cerrado una ventana, va a su baúl. */
	public static void alBaul(ServerPlayer j, ItemStack i) {
		Baul.recibir(j, List.of(i.copy()));
		j.sendSystemMessage(Texto.de("&f" + i.getHoverName().getString() + " &aestá en tu baúl"), true);
	}

	public static void avisar(ServerPlayer j) {
		j.sendSystemMessage(Texto.de("&fEste objeto es solo tuyo: puedes llevarlo encima o guardarlo en tu baúl"), true);
	}

	/** Donde puede dejarlo un momento, para encantarlo, mejorarlo o repararlo. */
	private static boolean mesa(AbstractContainerMenu m) {
		return m instanceof AnvilMenu || m instanceof EnchantmentMenu || m instanceof SmithingMenu || m instanceof GrindstoneMenu;
	}

	/** Si ese clic lo sacaría de su inventario. */
	public static boolean impide(AbstractContainerMenu menu, int hueco, int boton, ContainerInput tipo, Player quien) {
		if (!(quien instanceof ServerPlayer j) || mesa(menu)) {
			return false;
		}
		Slot s = hueco >= 0 && hueco < menu.slots.size() ? menu.getSlot(hueco) : null;
		ItemStack en = s == null ? ItemStack.EMPTY : s.getItem();
		boolean cabe = s != null && (s.container == j.getInventory() || Baul.es(s.container)), lleva = suyo(j, menu.getCarried()), hay = suyo(j, en);
		boolean impide = switch (tipo) {
			case PICKUP -> lleva && !cabe || lleva && en.has(DataComponents.BUNDLE_CONTENTS) || hay && menu.getCarried().has(DataComponents.BUNDLE_CONTENTS);
			case QUICK_CRAFT -> lleva && s != null && !cabe;
			case QUICK_MOVE -> hay && s.container == j.getInventory() && !(menu instanceof InventoryMenu) && !Baul.es(menu.getSlot(0).container);
			case SWAP -> !cabe && boton >= 0 && boton < j.getInventory().getContainerSize() && suyo(j, j.getInventory().getItem(boton));
			case THROW -> hay;
			default -> false;
		};
		if (impide) {
			avisar(j);
		}
		return impide;
	}

	// --- No se rompen --------------------------------------------------------------------------------------------------

	/** El daño que le queda después de un uso: a un arma especial le falta siempre un punto para romperse. */
	public static int aguanta(ItemStack i, int dano) {
		return dano >= i.getMaxDamage() && Armas.dueno(i) != null ? i.getMaxDamage() - 1 : dano;
	}

	static boolean rota(ItemStack i) {
		return i.isDamageableItem() && i.getDamageValue() >= i.getMaxDamage() - 1 && Armas.dueno(i) != null;
	}

	private static boolean agotada(Player quien, ItemStack i) {
		if (!(quien instanceof ServerPlayer j) || !rota(i)) {
			return false;
		}
		j.sendSystemMessage(Texto.de("&c" + i.getHoverName().getString() + " no tiene durabilidad. &fRepárala en el taller"), true);
		return true;
	}
}
