package gg.calvos.craft.juego;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Lo que solo sirve a su dueño: las armas y los escudos especiales ({@link Armas}) y los instrumentos y objetos del bazar ({@link Feria}). No lo pierde: al morir se queda en su inventario,
 * no se tira y solo se guarda en su baúl. Las armas se desgastan como cualquiera, pero no se rompen: al quedarse sin durabilidad dejan de servir hasta que Roque las repara en su taller ({@link Forja}).
 * Ni el yunque, ni la piedra de afilar, ni el encantamiento Reparación les quitan desgaste.
 */
public final class Propio {
	/** Lo que lleva cada uno en cada casilla mientras el juego reparte lo demás de quien acaba de morir. */
	private static final Map<UUID, Map<Integer, ItemStack>> APARTADO = new HashMap<>();
	/** Lo que tampoco se rompe sin ser de nadie (ver {@link #sinRomper}). */
	private static final String ENTERO = "calvoscraft_no_se_rompe";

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
			if (estado.getBlock() instanceof DecoratedPotBlock || estado.getBlock() instanceof ShelfBlock || ajeno && !(j.isSecondaryUseActive())) {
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

	/** Si lleva alguno así en su inventario, en el cursor o en la mesa que está usando, o si lo tiene en el baúl o expuesto en su parcela. */
	static boolean encima(ServerPlayer j, Predicate<ItemStack> es) {
		AbstractContainerMenu m = j.containerMenu;
		return Obra.lleva(j).values().stream().anyMatch(es) || es.test(m.getCarried()) || mesa(m) && m.slots.stream().anyMatch(s -> es.test(s.getItem())) || Baul.hay(j, es) || Expositor.cual(j.getUUID(), es) != null;
	}

	/** Donde puede dejarlo un momento, para encantarlo, mejorarlo o repararlo. */
	private static boolean mesa(AbstractContainerMenu m) {
		return m instanceof AnvilMenu || m instanceof EnchantmentMenu || m instanceof SmithingMenu || m instanceof GrindstoneMenu;
	}

	/** Si ese clic lo sacaría de su inventario. */
	public static boolean impide(AbstractContainerMenu menu, int hueco, int boton, ContainerInput tipo, Player quien) {
		if (!(quien instanceof ServerPlayer j)) {
			return false;
		}
		Slot s = hueco >= 0 && hueco < menu.slots.size() ? menu.getSlot(hueco) : null;
		ItemStack en = s == null ? ItemStack.EMPTY : s.getItem();
		boolean cabe = s != null && (s.container == j.getInventory() || Baul.es(s.container)), lleva = suyo(j, menu.getCarried()), hay = suyo(j, en);
		boolean enSaco = tipo == ContainerInput.PICKUP && (lleva && en.has(DataComponents.BUNDLE_CONTENTS) || hay && menu.getCarried().has(DataComponents.BUNDLE_CONTENTS));
		boolean impide = enSaco || !mesa(menu) && switch (tipo) {
			case PICKUP -> lleva && !cabe;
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

	/** Una pieza corriente que, en vez de romperse, deja de servir hasta que se repara. Se puede vender, encantar y reparar como cualquier otra. */
	public static ItemStack sinRomper(ItemStack i) {
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> t.putBoolean(ENTERO, true));
		return i;
	}

	/** Si es un arma especial, un arma personal o una pieza de {@link #sinRomper}. */
	public static boolean noSeRompe(ItemStack i) {
		CustomData d = i.get(DataComponents.CUSTOM_DATA);
		return d != null && (d.copyTag().getBooleanOr(ENTERO, false) || Armas.dueno(i) != null || Personales.es(i));
	}

	/** El daño que le queda después de un uso: a lo que no se rompe le falta siempre un punto para romperse. @param j quien la usa, para avisarle, o null */
	public static int aguanta(ItemStack i, int dano, ServerPlayer j) {
		int tope = i.getMaxDamage() - 1;
		if (dano < tope || !noSeRompe(i)) {
			return dano;
		}
		if (j != null && i.getDamageValue() < tope) {
			alTaller(j, Texto.aviso("").append(nombre(i, ChatFormatting.YELLOW)).append(Texto.de("&f se ha quedado sin durabilidad y necesita mantenimiento. Acude al Taller. ")));
			j.level().playSound(null, j.blockPosition(), SoundEvents.ITEM_BREAK.value(), SoundSource.PLAYERS, 0.8F, 0.8F);
			Armas.bajar(j, i);
		}
		return tope;
	}

	/** Ha intentado reparar un arma especial en el yunque, o gastar una personal. */
	public static void soloEnElTaller(Player quien, ItemStack otra) {
		if (quien instanceof ServerPlayer j && Personales.es(otra)) {
			j.sendSystemMessage(Texto.aviso("&fUn arma personal no se puede gastar para mejorar otra. Ponla en la primera casilla del yunque."));
		} else if (quien instanceof ServerPlayer j) {
			alTaller(j, Texto.aviso("&fLas armas y los escudos especiales no se reparan en el yunque. Acude al Taller. "));
		}
	}

	/** Cada jugador lee el de un objeto corriente en su idioma. */
	private static MutableComponent nombre(ItemStack i, ChatFormatting color) {
		return Component.empty().withStyle(color).append(i.getHoverName().copy().withStyle(color));
	}

	private static void alTaller(ServerPlayer j, MutableComponent aviso) {
		j.sendSystemMessage(aviso.append(Texto.boton("&e[Ir al Taller]", "/taller", "&7Una flecha te guía hasta el Taller")));
	}

	/** Si no le queda durabilidad y no se rompe: no sirve hasta que se repara. */
	public static boolean rota(ItemStack i) {
		return i.isDamageableItem() && i.getDamageValue() >= i.getMaxDamage() - 1 && noSeRompe(i);
	}

	/** Las armas especiales solo se reparan en el taller. @param pieza lo que se ha puesto en el yunque @param otra lo que se le añade @param sale lo que saldría @return lo que sale */
	public static ItemStack yunque(ItemStack pieza, ItemStack otra, ItemStack sale) {
		if (Personales.es(otra)) {
			return ItemStack.EMPTY; // Se gastaría, y la tienda daría otra.
		}
		if (sale.isEmpty() || Armas.dueno(pieza) == null && Armas.dueno(otra) == null) {
			return sale;
		}
		ItemStack igual = sale.copy();
		igual.setDamageValue(pieza.getDamageValue());
		if (!EnchantmentHelper.has(pieza, EnchantmentEffectComponents.REPAIR_WITH_XP)) {
			EnchantmentHelper.updateEnchantments(igual, l -> l.removeIf(e -> e.value().effects().has(EnchantmentEffectComponents.REPAIR_WITH_XP))); // No le serviría.
		}
		ItemStack antes = pieza.copy();
		antes.set(DataComponents.REPAIR_COST, igual.getOrDefault(DataComponents.REPAIR_COST, 0));
		if (Armas.dueno(otra) != null || pieza.isValidRepairItem(otra) || ItemStack.matches(igual, antes)) {
			return ItemStack.EMPTY;
		}
		return igual;
	}

	/** Si no sirve porque está sin durabilidad: además, se lo dice. Abrir puertas o cofres con ella en la mano sí se puede. */
	public static boolean agotada(Player quien, ItemStack i) {
		if (!(quien instanceof ServerPlayer j) || !rota(i)) {
			return false;
		}
		j.sendSystemMessage(nombre(i, ChatFormatting.RED).append(Texto.de("&c necesita mantenimiento. &fAcude al Taller: &e/taller")), true);
		return true;
	}
}
