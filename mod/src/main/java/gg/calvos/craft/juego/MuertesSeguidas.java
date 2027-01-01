package gg.calvos.craft.juego;

import eu.pb4.graves.GravesApi;
import eu.pb4.graves.config.ConfigManager;
import eu.pb4.graves.grave.Grave;
import eu.pb4.graves.grave.GraveInventoryMask;
import eu.pb4.graves.grave.GraveManager;
import eu.pb4.graves.grave.PositionedItemStack;
import eu.pb4.graves.other.GravesXPCalculation;
import eu.pb4.graves.other.PlayerAdditions;
import eu.pb4.graves.registry.GraveCompassComponent;
import eu.pb4.graves.registry.GravesRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Qué pasa al morir varias veces seguidas. Mientras la primera tumba siga protegida, lo nuevo va a parar a ella, con el tiempo que le quede;
 * si solo se llevaba la brújula, no se crea otra. La brújula vuelve en cada reaparición mientras quede una tumba por recoger.
 * Caso aparte: si quien derrota es un jugador, la tumba se queda donde se cae, porque él también puede abrirla.
 */
public final class MuertesSeguidas {
	/** Lo que añade GraveMixin a una tumba. */
	public interface Ampliable {
		void calvoscraft$anadir(List<PositionedItemStack> cosas, int experiencia);

		/** Si alguien más que su dueño puede abrirla antes de tiempo. */
		boolean calvoscraft$compartida();
	}

	/** Pasada una hora, la brújula deja de insistir en una tumba que nadie ha ido a recoger. */
	private static final int RECIENTE = 3600;

	private MuertesSeguidas() {
	}

	/** Hace menos de esos segundos. Con la hora del reloj: al reiniciar el servidor, el mod vuelve a contar desde cero la protección de las antiguas. */
	static boolean hace(Grave tumba, int segundos) {
		return System.currentTimeMillis() / 1000 - tumba.getCreationTime() < segundos;
	}

	/** Su tumba más reciente, o null. */
	public static Grave ultima(ServerPlayer j) {
		return todas(j).stream().max(Comparator.comparingLong(Grave::getId)).orElse(null);
	}

	/** Las que tiene sin recoger. */
	static List<Grave> todas(ServerPlayer j) {
		return GraveManager.INSTANCE == null ? List.of() : List.copyOf(GraveManager.INSTANCE.getByUuid(j.getUUID())).stream().filter(t -> !t.isRemoved()).toList();
	}

	/** La brújula no se guarda en la tumba: se da otra al reaparecer. Tampoco el Centinela ni las torretas (ver ObjetoBase). */
	public static void quitarBrujulas(ServerPlayer j) {
		Inventory i = j.getInventory();
		ObjetoBase.quitar(j);
		for (int n = 0; n < i.getContainerSize(); n++) {
			if (i.getItem(n).is(GravesRegistry.GRAVE_COMPASS_ITEM)) {
				i.setItem(n, ItemStack.EMPTY);
			}
		}
	}

	/** La primera que lleve, o nada. */
	static ItemStack quitarBrujula(ServerPlayer j) {
		Inventory i = j.getInventory();
		for (int n = 0; n < i.getContainerSize(); n++) {
			if (i.getItem(n).is(GravesRegistry.GRAVE_COMPASS_ITEM)) {
				return i.removeItemNoUpdate(n);
			}
		}
		return ItemStack.EMPTY;
	}

	/** @return si lo que llevaba está ya en una tumba suya de antes y no hay que crear otra */
	public static boolean acumular(ServerPlayer j, DamageSource golpe) {
		if (deJugador(j, golpe)) {
			return false;
		}
		Grave tumba = List.copyOf(GraveManager.INSTANCE.getByUuid(j.getUUID())).stream()
			.filter(t -> !t.isRemoved() && t.isProtected() && hace(t, GraveManager.INSTANCE.getProtectionTime()) && !((Ampliable) (Object) t).calvoscraft$compartida() && t.getLocation().asGlobalPos().dimension() == j.level().dimension())
			.max(Comparator.comparingLong(Grave::getId)).orElse(null);
		if (tumba == null) {
			return false;
		}
		List<PositionedItemStack> cosas = new ArrayList<>();
		for (GraveInventoryMask parte : GravesApi.getAllInventoryMasks()) {
			parte.addToGrave(j, (que, hueco, datos, marcas) -> cosas.add(new PositionedItemStack(que, hueco, parte, datos, Set.of(marcas))));
		}
		int experiencia = 0;
		GravesXPCalculation calculo = ConfigManager.getConfig().storage.xpStorageType;
		if (calculo != GravesXPCalculation.DROP) {
			experiencia = calculo.converter.calc(j);
			j.experienceLevel = 0;
		}
		((Ampliable) (Object) tumba).calvoscraft$anadir(cosas, experiencia);
		GraveManager.INSTANCE.setDirty();
		((PlayerAdditions) j).graves$setLastGrave(tumba.getId());
		return true;
	}

	private static boolean deJugador(ServerPlayer j, DamageSource golpe) {
		return golpe.getEntity() instanceof ServerPlayer a && a != j || j.getLastHurtByMob() instanceof ServerPlayer b && b != j;
	}

	/** Si esta vez no ha dejado nada, la brújula vuelve a señalar la que aún tiene. */
	public static void conservar(ServerPlayer j) {
		Grave tumba = ultima(j);
		if (tumba != null && hace(tumba, RECIENTE) && ((PlayerAdditions) j).graves$lastGrave() == -1) {
			((PlayerAdditions) j).graves$setLastGrave(tumba.getId());
		}
	}

	/** Recogida una tumba, la brújula pasa a señalar la siguiente, si queda alguna y no hay ya otra brújula para ella. */
	public static void siguiente(ItemStack brujula, ServerPlayer j) {
		GraveCompassComponent dato = brujula.get(GraveCompassComponent.TYPE);
		if (dato == null || dato.convertToVanilla() || GraveManager.INSTANCE.getId(dato.graveId()) != null) {
			return;
		}
		Grave otra = ultima(j);
		if (otra != null && hace(otra, RECIENTE) && !j.getInventory().contains(i -> i.has(GraveCompassComponent.TYPE) && i.get(GraveCompassComponent.TYPE).graveId() == otra.getId())) {
			brujula.set(GraveCompassComponent.TYPE, new GraveCompassComponent(otra.getId(), false));
		}
	}

	/** Recién reaparecido: dónde están las cosas y quién puede abrir la tumba. */
	static void renacer(ServerPlayer j) {
		Grave tumba = ultima(j);
		if (tumba == null || ((PlayerAdditions) j).graves$lastGrave() == -1) {
			return;
		}
		String quien = !tumba.isProtected() ? "&fTu tumba sigue guardando tus objetos, pero ya puede abrirla cualquiera. "
			: ((Ampliable) (Object) tumba).calvoscraft$compartida() ? "&fTus objetos están en tu tumba, pero quien te ha derrotado también puede abrirla. "
			: "&fTu tumba guarda tus objetos sin fecha límite. Durante &e" + minutos(tumba) + "&f, solo puedes abrirla tú. ";
		if ((!tumba.isProtected() || ((Ampliable) (Object) tumba).calvoscraft$compartida()) && tumba.getItems().stream().anyMatch(c -> Personales.es(c.stack()))) {
			quien += "Lo que es personal no se lo puede llevar. ";
		}
		j.sendSystemMessage(Texto.aviso(quien + "La brújula señala hacia ella. ").append(Texto.boton("&e[Ver la tumba]", "/tumba", "&7Contenido, ubicación y viaje por ¤" + ViajeTumba.PRECIO)));
	}

	static long segundos(Grave tumba) {
		return tumba.getTimeLeft(GraveManager.INSTANCE.getProtectionTime(), ConfigManager.getConfig().protection.useRealTime);
	}

	static String minutos(Grave tumba) {
		long m = Math.max(1, Math.round(segundos(tumba) / 60.0));
		return m == 1 ? "1 minuto" : m + " minutos";
	}

	/** El comando /tumba: lo mismo que se ve con la brújula. */
	static void ver(ServerPlayer j) {
		Grave tumba = ultima(j);
		if (tumba == null) {
			j.sendSystemMessage(Texto.aviso("&fNo tienes ninguna tumba pendiente."));
		} else {
			tumba.openUi(j, false, false);
		}
	}
}
