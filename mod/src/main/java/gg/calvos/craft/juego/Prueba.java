package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Lugares;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * El instrumento que se prueba en Musicalvos ({@link Instrumentos}): dura quince segundos o hasta salir del local, y vuelve solo a la tienda. También el que se presta por más tiempo ({@link #prestar}).
 * Lleva un sello que solo vale mientras dura: uno sin prueba en marcha no suena y desaparece. No sale de su casilla (ver {@link ObjetoBase#impide}).
 */
public final class Prueba {
	static final int DURA = 15 * 20;
	/** Lo que lleva el objeto para saber que es prestado, y cómo empieza si es para probarlo en la tienda. */
	public static final String SELLO = "calvoscraft_prueba", DE_TIENDA = "tienda-";
	/** Cuántos pueden probar a la vez, para que no sea un ruido. */
	private static final int A_LA_VEZ = 4;
	private static final float MENOS_FUERTE = 0.6F;
	private static final int REPASO = 20;
	/** Con un préstamo largo, cuántos segundos antes de que acabe se empieza a avisar. */
	private static final int AVISA = 30;

	/** Por qué ha vuelto a la tienda. OTRO: ha cambiado de modo, ha entrado en un juego o lo ha perdido. */
	enum Fin { TIEMPO, ZONA, MUERTE, SALIDA, OTRO }

	private static final class Prestado {
		final Feria.Objeto objeto;
		final String sello;
		final int hasta;
		/** Dónde vale, y a quién se avisa al acabar; null si es una prueba de la tienda. */
		final Predicate<ServerPlayer> zona;
		final BiConsumer<ServerPlayer, Fin> alAcabar;
		/** Hasta cuándo se ve la nota que ha tocado, que también dice los segundos. */
		int nota;

		Prestado(Feria.Objeto objeto, int hasta, Predicate<ServerPlayer> zona, BiConsumer<ServerPlayer, Fin> alAcabar) {
			this.objeto = objeto;
			this.sello = (alAcabar == null ? DE_TIENDA : "") + UUID.randomUUID();
			this.hasta = hasta;
			this.zona = zona;
			this.alAcabar = alAcabar;
		}

		boolean prueba() {
			return this.alAcabar == null;
		}
	}

	private static final Map<UUID, Prestado> EN_MARCHA = new HashMap<>();
	/** Los que ya se le han ofrecido en el chat desde que entró en la tienda: con una vez basta, aunque pruebe diez veces el mismo. */
	private static final Map<UUID, Set<String>> OFRECIDOS = new HashMap<>();

	private Prueba() {
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static String sello(ItemStack i) {
		CustomData d = i.isEmpty() ? null : i.get(DataComponents.CUSTOM_DATA);
		return d == null ? "" : d.copyTag().getStringOr(SELLO, "");
	}

	public static boolean es(ItemStack i) {
		return !sello(i).isEmpty();
	}

	static boolean activa(ServerPlayer j) {
		return EN_MARCHA.containsKey(j.getUUID());
	}

	/** Si ese es el que está probando ahora. */
	static boolean vale(ServerPlayer j, ItemStack i) {
		Prestado p = EN_MARCHA.get(j.getUUID());
		return p != null && p.sello.equals(sello(i));
	}

	/** El clic en Lola o en su mostrador mientras prueba uno: es una nota más. @return si la ha tocado */
	static boolean toca(ServerPlayer j) {
		Prestado p = EN_MARCHA.get(j.getUUID());
		return p != null && p.prueba() && vale(j, j.getMainHandItem()) && Feria.toca(j, p.objeto.clave());
	}

	static boolean dentro(ServerPlayer j) {
		return Lugares.enLocal(j, Instrumentos.LOCAL);
	}

	/** En la tienda se toca más bajo. */
	static float volumen(ServerPlayer j) {
		return activa(j) || dentro(j) ? MENOS_FUERTE : 1;
	}

	/** Lo que falta, para añadirlo a la nota que se lee sobre la barra de objetos. */
	static String queda(ServerPlayer j) {
		Prestado p = EN_MARCHA.get(j.getUUID());
		if (p == null) {
			return "";
		}
		p.nota = ahora() + REPASO;
		return p.prueba() || segundos(p) <= AVISA ? " &7· &e" + segundos(p) + " s" : "";
	}

	/** Los tics que le quedan, o cero si no está probando ninguno. */
	static int faltan(ServerPlayer j) {
		Prestado p = EN_MARCHA.get(j.getUUID());
		return p == null ? 0 : Math.max(1, p.hasta - ahora());
	}

	private static int segundos(Prestado p) {
		return Math.max(1, Math.ceilDiv(p.hasta - ahora(), 20));
	}

	/** @return por qué no puede, o null si ya lo tiene en la mano */
	static String empezar(ServerPlayer j, Feria.Objeto o) {
		if (!puede(j)) {
			return "Vuelve al modo supervivencia para probarlo.";
		}
		if (!dentro(j)) {
			return "Entra en la tienda para probarlo.";
		}
		if (prestada(j) != null) {
			return "Ya llevas un instrumento prestado: devuélvelo antes de probar otro.";
		}
		if (!activa(j) && EN_MARCHA.values().stream().filter(Prestado::prueba).count() >= A_LA_VEZ) {
			return "Hay " + A_LA_VEZ + " personas probando instrumentos. Espera unos segundos.";
		}
		devolver(j, null);
		return entregar(j, new Prestado(o, ahora() + DURA, Prueba::dentro, null));
	}

	/**
	 * Lo deja prestado: suena dentro de una zona durante un rato, no ocupa las plazas de la tienda y vuelve solo. No es suyo ni cuenta como tal.
	 *
	 * @param alAcabar se avisa cuando vuelve sin que se haya llamado a {@link #recoger}; si se ha ido del servidor, antes de guardar sus datos
	 * @return por qué no puede, o null si ya lo tiene en la mano
	 */
	static String prestar(ServerPlayer j, String clave, int segundos, Predicate<ServerPlayer> zona, BiConsumer<ServerPlayer, Fin> alAcabar) {
		Feria.Objeto o = Feria.de(clave);
		if (o == null || !puede(j)) {
			return "Vuelve al modo supervivencia para llevarte un instrumento prestado.";
		}
		devolver(j, null);
		return entregar(j, new Prestado(o, ahora() + segundos * 20, zona, alAcabar));
	}

	/** La clave del que lleva prestado, o null. Las pruebas de la tienda no cuentan. */
	static String prestada(ServerPlayer j) {
		Prestado p = EN_MARCHA.get(j.getUUID());
		return p == null || p.prueba() ? null : p.objeto.clave();
	}

	/** Devuelve el prestado, sin avisar. @return si llevaba uno */
	static boolean recoger(ServerPlayer j) {
		boolean lleva = prestada(j) != null;
		if (lleva) {
			devolver(j, null);
		}
		return lleva;
	}

	private static String entregar(ServerPlayer j, Prestado p) {
		Inventory i = j.getInventory();
		int hueco = i.getSelectedItem().isEmpty() ? i.getSelectedSlot() : -1;
		for (int n = 0; n < Inventory.getSelectionSize() && hueco < 0; n++) {
			hueco = i.getItem(n).isEmpty() ? n : -1;
		}
		if (hueco < 0) {
			return "Deja libre un hueco de la barra de objetos para " + (p.prueba() ? "probarlo." : "llevarlo.");
		}
		ItemStack prestado = Feria.objeto(p.objeto, j);
		CustomData.update(DataComponents.CUSTOM_DATA, prestado, t -> t.putString(SELLO, p.sello));
		// Con un nombre puesto a mano, el libro de recetas no lo gasta como si fuera papel.
		prestado.set(DataComponents.CUSTOM_NAME, Texto.de(p.objeto.rareza().color + p.objeto.nombre() + (p.prueba() ? " &7(prueba)" : " &7(préstamo)")).withStyle(s -> s.withItalic(false)));
		EN_MARCHA.put(j.getUUID(), p);
		Feria.parar(j);
		i.setItem(hueco, prestado);
		i.setSelectedSlot(hueco);
		j.connection.send(new ClientboundSetHeldSlotPacket(hueco));
		return null;
	}

	/** Mientras crea, juega o mira, lleva otro inventario. */
	private static boolean puede(ServerPlayer j) {
		return j.isAlive() && !j.isSpectator() && !j.isCreative() && Sesion.iniciada(j) && !Obra.activa(j) && !Juegos.juega(j);
	}

	/** Lo retira. @param fin por qué, o null si lo ha devuelto o va a coger otro */
	private static void devolver(ServerPlayer j, Fin fin) {
		Prestado p = EN_MARCHA.remove(j.getUUID());
		retirar(j);
		if (p != null && !p.prueba() && fin != null) {
			p.alAcabar.accept(j, fin);
			return;
		}
		// Se le dice si sigue ahí.
		if (p == null || !p.prueba() || fin != Fin.TIEMPO && fin != Fin.ZONA && fin != Fin.OTRO || !puede(j)) {
			return;
		}
		j.level().playSound(null, j.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 0.8F);
		String dice = "&fPrueba terminada: has devuelto el instrumento.";
		if (Feria.tiene(j.getUUID(), p.objeto) || !OFRECIDOS.computeIfAbsent(j.getUUID(), k -> new HashSet<>()).add(p.objeto.clave())) {
			j.sendSystemMessage(Texto.de(dice), true);
			return;
		}
		j.sendSystemMessage(Texto.de(""), true);
		j.sendSystemMessage(Texto.aviso(dice + " ").append(Texto.boton("&a[" + p.objeto.nombre() + ": ¤" + Texto.numero(Bazar.precioPara(j.getUUID(), p.objeto.clave())) + "]", "/instrumentos ver " + p.objeto.clave(), "&7Haz clic para verlo en la tienda")));
	}

	/** Quita de su inventario, del cursor y de las casillas de fabricar los que lleve. */
	private static void retirar(ServerPlayer j) {
		Inventory i = j.getInventory();
		boolean habia = false;
		for (int n = 0; n < i.getContainerSize(); n++) {
			if (es(i.getItem(n))) {
				i.setItem(n, ItemStack.EMPTY);
				habia = true;
			}
		}
		if (es(j.containerMenu.getCarried())) {
			j.containerMenu.setCarried(ItemStack.EMPTY);
			habia = true;
		}
		var fabrica = j.inventoryMenu.getCraftSlots();
		for (int n = 0; n < fabrica.getContainerSize(); n++) {
			if (es(fabrica.getItem(n))) {
				fabrica.setItem(n, ItemStack.EMPTY);
				habia = true;
			}
		}
		if (habia && j.connection != null) {
			(j.containerMenu instanceof InventoryMenu ? j.inventoryMenu : j.containerMenu).sendAllDataToRemote();
		}
	}

	/** Al entrar, por si el servidor se detuvo con una en marcha; y al salir, antes de guardar. */
	public static void limpiar(ServerPlayer j) {
		devolver(j, Fin.SALIDA);
	}

	public static void terminarTodas(MinecraftServer s) {
		s.getPlayerList().getPlayers().forEach(Prueba::limpiar);
	}

	/** Recién llegado a otro sitio. */
	public static void alViajar(ServerPlayer j) {
		Prestado p = EN_MARCHA.get(j.getUUID());
		if (p != null && !p.zona.test(j)) {
			devolver(j, Fin.ZONA);
		}
	}

	private static Fin acaba(ServerPlayer j, Prestado p, int ahora) {
		return !j.isAlive() ? Fin.MUERTE : !puede(j) || !j.getInventory().contains(i -> p.sello.equals(sello(i))) ? Fin.OTRO : ahora >= p.hasta ? Fin.TIEMPO : p.zona.test(j) ? null : Fin.ZONA;
	}

	public static void tick(MinecraftServer s) {
		int ahora = s.getTickCount();
		if (!EN_MARCHA.isEmpty()) {
			for (UUID id : new ArrayList<>(EN_MARCHA.keySet())) {
				ServerPlayer j = s.getPlayerList().getPlayer(id);
				Prestado p = EN_MARCHA.get(id);
				Fin fin = j == null ? null : acaba(j, p, ahora);
				if (j == null) {
					EN_MARCHA.remove(id);
				} else if (fin != null) {
					devolver(j, fin);
				} else if ((p.hasta - ahora) % REPASO == 0 && ahora >= p.nota && (p.prueba() || segundos(p) <= AVISA)) {
					j.sendSystemMessage(Texto.de((!p.prueba() ? "&f" + p.objeto.nombre() + " en préstamo" : j.isUsingItem() ? "&fPrueba" : "&fClic derecho para tocar") + " &7· &e" + segundos(p) + " s"), true);
				}
			}
		}
		if (ahora % REPASO == 0) {
			OFRECIDOS.keySet().removeIf(id -> {
				ServerPlayer j = s.getPlayerList().getPlayer(id);
				return j == null || !activa(j) && !dentro(j);
			});
			for (ServerPlayer j : List.copyOf(s.getPlayerList().getPlayers())) {
				if (!activa(j) && j.getInventory().contains(Prueba::es)) {
					retirar(j);
				}
			}
		}
	}
}
