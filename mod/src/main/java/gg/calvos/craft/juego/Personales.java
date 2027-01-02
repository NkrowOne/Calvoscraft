package gg.calvos.craft.juego;

import com.google.gson.JsonElement;
import eu.pb4.graves.grave.Grave;
import eu.pb4.graves.grave.PositionedItemStack;
import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;

/**
 * Las armas que se compran o se registran en la Armería y las mochilas de la Sastrería. Llevan el nombre de su dueño: nadie más puede cogerlas. A diferencia de lo de {@link Propio}, sí se pierden: van a la tumba, se tiran
 * y se guardan en cualquier cofre; pero la tienda apunta cómo estaban y se recuperan pagando una parte. Cada pieza tiene un número, y cada vez que se recupera sube su vez: la anterior deja de valer esté donde esté, así que nunca hay dos.
 * De una mochila no se apunta lo que lleva dentro, que sigue en la antigua y se le saca al encontrarla.
 */
public final class Personales {
	private static final String MARCA = "calvoscraft_personal", DE = "de", NUMERO = "n", VEZ = "v";
	private static final int REPASO = 20;
	/** Las que se apuntan de cada uno. Al pasar de ahí, la más antigua que no lleve encima vuelve a ser corriente. */
	private static final int CABEN = 40;
	/** El desgaste se apunta cuando cambia esta parte de lo que aguanta. */
	private static final int APUNTE = 20;
	/** Lo que se paga al registrar y al recuperar: una parte de lo que cuesta. */
	private static final int PARTE = 4;

	/** Una pieza, tal y como estaba la última vez que la llevaba. Sin objeto, ya es corriente. */
	static final class Pieza {
		int vez;
		JsonElement objeto;
		private transient ItemStack visto;

		/** Vacío si es de un mod que ya no está. */
		private ItemStack visto() {
			if (this.visto == null) {
				this.visto = this.objeto == null ? ItemStack.EMPTY : ItemStack.CODEC.parse(Puestos.formato(), this.objeto).result().orElse(ItemStack.EMPTY);
			}
			return this.visto;
		}

		private void apuntar(ItemStack foto) {
			this.visto = foto;
			this.objeto = ItemStack.CODEC.encodeStart(Puestos.formato(), foto).getOrThrow();
		}
	}

	/** Una que su dueño no lleva. @param tumba en la que sigue, o null */
	record Perdida(int numero, ItemStack objeto, int precio, Grave tumba) {
		boolean mochila() {
			return Mochila.es(this.objeto);
		}

		/** Mientras la tumba está protegida, hay que ir a por ella. */
		boolean activa() {
			return this.tumba != null && this.tumba.isProtected();
		}

		/** Cuánto falta para que la tienda pueda darle otra. */
		String espera() {
			return this.tumba.isTimeProtected() ? MuertesSeguidas.minutos(this.tumba) : "";
		}
	}

	private Personales() {
	}

	// --- La marca ---------------------------------------------------------------------------------------------------

	private static CompoundTag marca(ItemStack i) {
		CustomData d = i.isEmpty() ? null : i.get(DataComponents.CUSTOM_DATA);
		return d == null ? new CompoundTag() : d.copyTag().getCompoundOrEmpty(MARCA);
	}

	/** De quién es, o null si no es de nadie. */
	static UUID dueno(ItemStack i) {
		return marca(i).getString(DE).map(UUID::fromString).orElse(null);
	}

	public static boolean es(ItemStack i) {
		return dueno(i) != null;
	}

	/** Cuál es, entre las de su dueño. */
	static int numero(ItemStack i) {
		return marca(i).getIntOr(NUMERO, 0);
	}

	private static Pieza pieza(UUID de, ItemStack i) {
		return Parcelas.cuenta(de).personales.get(numero(i));
	}

	/** Si su dueño ya ha recuperado otra en su lugar. */
	static boolean anulada(ItemStack i) {
		UUID de = dueno(i);
		Pieza p = de == null ? null : pieza(de, i);
		return p != null && marca(i).getIntOr(VEZ, 0) < p.vez;
	}

	private static String rotulo(ItemStack i) {
		return Mochila.es(i) ? "Mochila personal de " : "Arma personal de ";
	}

	private static void marcar(ItemStack i, ServerPlayer j, int numero, int vez) {
		limpiar(i);
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> {
			CompoundTag d = new CompoundTag();
			d.putString(DE, j.getUUID().toString());
			d.putInt(NUMERO, numero);
			d.putInt(VEZ, vez);
			t.put(MARCA, d);
		});
		List<Component> l = new ArrayList<>(i.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
		l.add(firma(i, j));
		i.set(DataComponents.LORE, new ItemLore(l));
	}

	private static Component firma(ItemStack i, ServerPlayer j) {
		return Botonera.linea("&7" + rotulo(i) + "&f" + j.getGameProfile().name());
	}

	/** Si su dueño ha cambiado de nombre, el objeto lleva el nuevo. */
	private static void renombrar(ItemStack i, ServerPlayer j) {
		List<Component> l = i.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
		String dice = rotulo(i), suya = dice + j.getGameProfile().name();
		if (l.stream().map(Component::getString).anyMatch(x -> x.startsWith(dice) && !x.equals(suya))) {
			i.set(DataComponents.LORE, new ItemLore(l.stream().map(x -> x.getString().startsWith(dice) ? firma(i, j) : x).toList()));
		}
	}

	/** Vuelve a ser un objeto corriente. */
	private static void limpiar(ItemStack i) {
		if (!es(i)) {
			return;
		}
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> t.remove(MARCA));
		List<Component> quedan = i.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream().filter(x -> !x.getString().startsWith(rotulo(i))).toList();
		if (quedan.isEmpty()) {
			i.remove(DataComponents.LORE);
		} else {
			i.set(DataComponents.LORE, new ItemLore(quedan));
		}
	}

	// --- Lo que vale -------------------------------------------------------------------------------------------------

	/** Lo que cuesta recuperar esa arma o esa mochila, o 0 si no es de las que se registran: las de madera y piedra, y los escudos, no. */
	static int precio(ItemStack i) {
		int cuesta = Mochila.es(i) ? MenuMochila.precio(Mochila.aspecto(i).talla()) + (Mochila.recoge(i) > 0 ? Mochila.MEJORA : 0) : Armeria.vale(i);
		return cuesta == 0 ? 0 : Math.max(10, Math.round(cuesta / (float) PARTE / 10) * 10);
	}

	/** Si es un arma corriente a la que se le puede poner dueño. */
	private static boolean sirve(ItemStack i) {
		return !i.isEmpty() && !Mochila.es(i) && !es(i) && !Propio.es(i) && !Prueba.es(i) && precio(i) > 0;
	}

	/** Las mejores, primero: por lo que cuestan, por sus encantamientos y por lo que les queda. */
	private static final Comparator<ItemStack> MEJOR = Comparator.<ItemStack>comparingInt(i -> -precio(i))
		.thenComparingInt(i -> -i.getEnchantments().entrySet().stream().mapToInt(e -> e.getIntValue()).sum()).thenComparingInt(ItemStack::getDamageValue);

	// --- Ponerle dueño -------------------------------------------------------------------------------------------------

	/** Lo que compra en la Armería, ya a su nombre si es un arma. */
	static ItemStack comprada(ServerPlayer j, ItemStack i) {
		if (sirve(i)) {
			ponerDueno(j, i);
			contar(j, i, " está en tu inventario y es solo tuya. Si la pierdes, recupérala aquí, en «Mis armas».");
		}
		return i;
	}

	/** En el chat, qué es y dónde está. */
	static void contar(ServerPlayer j, ItemStack i, String que) {
		j.sendSystemMessage(Texto.aviso("&e" + Toldo.nombre(j, i) + "&f:" + que));
	}

	/** A partir de ahora es suya. Vale también para una mochila. */
	static void ponerDueno(ServerPlayer j, ItemStack i) {
		hacerSitio(j);
		Parcelas.cambiar(j.getUUID(), c -> {
			marcar(i, j, ++c.personal, 0);
			Pieza p = new Pieza();
			p.apuntar(foto(i));
			c.personales.put(c.personal, p);
		});
	}

	private static void hacerSitio(ServerPlayer j) {
		Map<Integer, Pieza> suyas = Parcelas.cuenta(j.getUUID()).personales;
		if (suyas.values().stream().filter(p -> p.objeto != null).count() < CABEN) {
			return;
		}
		Set<Integer> lleva = lleva(j);
		suyas.entrySet().stream().filter(e -> e.getValue().objeto != null && !lleva.contains(e.getKey())).map(Map.Entry::getKey).findFirst().ifPresent(n -> Parcelas.cambiar(j.getUUID(), c -> {
			Pieza p = c.personales.get(n);
			if (p.vez == 0) {
				c.personales.remove(n); // No hay otras anteriores de las que acordarse.
			} else {
				p.objeto = null;
				p.visto = null;
			}
		}));
	}

	/** Las armas corrientes que lleva encima y puede registrar, la mejor primero, con la casilla de cada una. */
	static Map<Integer, ItemStack> registrables(ServerPlayer j) {
		Map<Integer, ItemStack> van = new LinkedHashMap<>();
		if (!Obra.activa(j)) {
			List<ItemStack> lleva = j.getInventory().getNonEquipmentItems();
			IntStream.range(0, lleva.size()).boxed().filter(n -> sirve(lleva.get(n))).sorted(Comparator.comparing(lleva::get, MEJOR)).forEach(n -> van.put(n, lleva.get(n)));
		}
		return van;
	}

	/** @param cual la que se le ha enseñado @param visto el precio que tenía delante */
	static String registrar(ServerPlayer j, ItemStack cual, int visto) {
		if (registrables(j).values().stream().noneMatch(i -> i == cual) || precio(cual) != visto) {
			return "Ya no llevas esa arma.";
		}
		if (!Parcelas.pagar(j.getUUID(), visto, "Registro de armas")) {
			return Compras.faltan(j, visto);
		}
		ponerDueno(j, cual);
		contar(j, cual, " es solo tuya y nadie más puede cogerla. Si la pierdes, recupérala aquí, en «Mis armas».");
		Mercado.asentar(j);
		Compras.sonar(j, true);
		return "Registrada. Ya es solo tuya.";
	}

	// --- Lo que lleva y lo que le falta -----------------------------------------------------------------------------------

	/** Como se guarda: sin lo que lleva dentro ni la flecha que tuviera cargada. */
	private static ItemStack foto(ItemStack i) {
		ItemStack f = i.copyWithCount(1);
		f.remove(DataComponents.CONTAINER);
		f.remove(DataComponents.CHARGED_PROJECTILES);
		return f;
	}

	private static void contar(UUID id, ItemStack i, Set<Integer> van) {
		if (i.isEmpty()) {
			return;
		}
		if (id.equals(dueno(i)) && !anulada(i)) {
			van.add(numero(i));
		}
		i.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().forEach(x -> contar(id, x, van));
		i.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).itemCopies().forEach(x -> contar(id, x, van));
	}

	/** Los números de las que tiene a mano: en el inventario, en la mochila o en el baúl. */
	private static Set<Integer> lleva(ServerPlayer j) {
		Set<Integer> van = new HashSet<>();
		Propio.encima(j, i -> {
			contar(j.getUUID(), i, van);
			return false;
		});
		return van;
	}

	private static List<Perdida> perdidas(ServerPlayer j, Predicate<ItemStack> cuales) {
		Map<Integer, Pieza> suyas = Parcelas.cuenta(j.getUUID()).personales;
		if (suyas.isEmpty()) {
			return List.of();
		}
		Set<Integer> lleva = lleva(j);
		return suyas.entrySet().stream().filter(e -> !lleva.contains(e.getKey()) && !e.getValue().visto().isEmpty() && cuales.test(e.getValue().visto()))
			.sorted(Comparator.comparing(e -> e.getValue().visto(), MEJOR)).map(e -> new Perdida(e.getKey(), limpia(e.getValue().visto()), precio(e.getValue().visto()), enTumba(j, e.getKey()))).toList();
	}

	/** La tumba en la que sigue, o null. */
	private static Grave enTumba(ServerPlayer j, int numero) {
		return MuertesSeguidas.todas(j).stream().filter(t -> {
			Set<Integer> van = new HashSet<>();
			t.getItems().forEach(c -> contar(j.getUUID(), c.stack(), van));
			return van.contains(numero);
		}).findFirst().orElse(null);
	}

	/** Las que ya no valen desaparecen también de sus tumbas; si no queda nada más, con la tumba. */
	private static void limpiarTumbas(ServerPlayer j) {
		for (Grave t : MuertesSeguidas.todas(j)) {
			boolean algo = false;
			for (PositionedItemStack c : t.getItems()) {
				if (!c.isEmpty() && anulada(c.stack()) && !c.stack().has(DataComponents.CONTAINER)) {
					c.stack().setCount(0);
					algo = true;
				}
			}
			if (algo && !t.tryBreak(CalvosCraft.servidor(), j)) {
				t.updateDisplay();
			}
		}
	}

	private static ItemStack limpia(ItemStack i) {
		ItemStack otra = i.copy();
		limpiar(otra);
		return otra;
	}

	/** Las armas a su nombre que lleva encima o tiene en el baúl, la mejor primero, con el número de cada una. */
	static Map<Integer, ItemStack> suyas(ServerPlayer j) {
		Set<Integer> lleva = lleva(j);
		Map<Integer, ItemStack> van = new LinkedHashMap<>();
		Parcelas.cuenta(j.getUUID()).personales.entrySet().stream().filter(e -> lleva.contains(e.getKey()) && !e.getValue().visto().isEmpty() && !Mochila.es(e.getValue().visto()))
			.sorted(Comparator.comparing(e -> e.getValue().visto(), MEJOR)).forEach(e -> van.put(e.getKey(), limpia(e.getValue().visto())));
		return van;
	}

	/** Las armas que no lleva encima ni tiene en el baúl, la mejor primero. */
	static List<Perdida> armas(ServerPlayer j) {
		return perdidas(j, i -> !Mochila.es(i));
	}

	/** Las armas y los escudos de Fausto que le faltan. No se pierden al morir ni se pueden tirar; si aun así falta alguno, es gratis. */
	static List<Armas.Arma> especiales(ServerPlayer j) {
		return Stream.concat(Armas.TODAS.stream(), Armas.ESCUDOS.stream()).filter(a -> Armas.tiene(j.getUUID(), a) && !Armas.laTiene(j, a)).toList();
	}

	static List<Perdida> mochilas(ServerPlayer j) {
		return perdidas(j, Mochila::es);
	}

	/** Por qué no se le da todavía. */
	static String sigueEnTumba() {
		return "Aún está activa en tu tumba.";
	}

	/** Le da otra igual, y la anterior deja de valer. @param visto el precio que tenía delante */
	static String recuperar(ServerPlayer j, int numero, int visto) {
		Perdida q = perdidas(j, i -> true).stream().filter(x -> x.numero == numero).findFirst().orElse(null);
		if (q == null || q.precio != visto) {
			return "Ya la tienes: mira en tu inventario o en tu baúl.";
		}
		if (q.activa()) {
			return sigueEnTumba();
		}
		boolean puesta = q.mochila() && j.getInventory().getItem(Mochila.PUESTA).isEmpty();
		if (!puesta && Mercado.lleno(j)) {
			return Compras.lleno(j);
		}
		if (!Parcelas.pagar(j.getUUID(), q.precio, q.mochila() ? "Recuperaciones de mochilas" : "Recuperaciones de armas")) {
			return Compras.faltan(j, q.precio);
		}
		ItemStack i = q.objeto.copy();
		Parcelas.cambiar(j.getUUID(), c -> {
			Pieza p = c.personales.get(numero);
			marcar(i, j, numero, ++p.vez);
			p.apuntar(foto(i));
		});
		// Antes de entregarla: al guardarla en el inventario, esta pila se queda vacía.
		contar(j, i, puesta ? " la llevas puesta." : " está en tu inventario.");
		if (q.mochila()) {
			Mochila.estrenar(j, i);
		} else {
			j.getInventory().add(i);
		}
		limpiarTumbas(j);
		Mercado.asentar(j);
		Compras.sonar(j, true);
		return q.mochila() ? "Aquí la tienes, como nueva." : "Aquí la tienes, tal y como estaba.";
	}

	// --- Nadie más la coge ------------------------------------------------------------------------------------------------

	/** De quién es, si es de otro: una de estas o un premio a nombre de alguien. */
	private static UUID ajeno(Player quien, ItemStack i) {
		UUID de = dueno(i);
		if (de == null) {
			de = Recompensas.dueno(i);
		}
		return de == null || de.equals(quien.getUUID()) ? null : de;
	}

	/** @param barra si no hay un menú delante que tape lo de encima del inventario rápido */
	private static void decirDeQuien(ServerPlayer j, ItemStack i, UUID de, boolean barra) {
		j.sendSystemMessage(Component.empty().append(i.getHoverName().copy()).append(Texto.de("&f es de &e" + Parcelas.nombre(de) + "&f: nadie más puede cogerl" + (Mochila.es(i) || es(i) ? "a" : "o"))), barra);
	}

	/** Si no puede llevárselo del suelo. */
	public static boolean noEsSuyo(Player quien, ItemEntity e) {
		UUID de = quien instanceof ServerPlayer ? ajeno(quien, e.getItem()) : null;
		if (de != null && quien.tickCount % 20 == 0) {
			decirDeQuien((ServerPlayer) quien, e.getItem(), de, true);
		}
		return de != null;
	}

	/** Si ese clic sacaría de un cofre algo de otro. */
	public static boolean impide(AbstractContainerMenu menu, int hueco, Player quien) {
		if (!(quien instanceof ServerPlayer j) || hueco < 0 || hueco >= menu.slots.size() || menu.getSlot(hueco).container == j.getInventory()) {
			return false;
		}
		ItemStack i = menu.getSlot(hueco).getItem();
		UUID de = ajeno(j, i);
		if (de != null) {
			decirDeQuien(j, i, de, false);
		}
		return de != null;
	}

	/**
	 * Al recoger una tumba. De una mochila ajena, o de una que su dueño ya ha recuperado, se lleva lo que hay dentro.
	 * @return si ese objeto se queda en la tumba
	 */
	public static boolean seQueda(ServerPlayer j, ItemStack i) {
		boolean anulada = anulada(i), ajeno = ajeno(j, i) != null;
		if (!anulada && !ajeno) {
			return false;
		}
		if (Mochila.es(i)) {
			Mochila.pasar(i, j.getInventory());
		}
		if (anulada && !i.has(DataComponents.CONTAINER)) {
			i.setCount(0);
		}
		return true;
	}

	/** De quién es, si es de otro y por eso no lo puede coger; o null. */
	static String intransferible(ServerPlayer j, ItemStack i) {
		UUID de = ajeno(j, i);
		return de == null ? null : Parcelas.nombre(de);
	}

	// --- Cada segundo --------------------------------------------------------------------------------------------------------

	private static void repasar(ServerPlayer j) {
		Inventory lleva = j.getInventory();
		for (int n = 0; n < lleva.getContainerSize(); n++) {
			ItemStack i = lleva.getItem(n);
			UUID de = dueno(i);
			if (de == null) {
				if (n == Mochila.PUESTA && Mochila.es(i)) {
					ponerDueno(j, i); // Una de antes de que tuvieran dueño: es de quien la lleva puesta.
				}
				continue;
			}
			Pieza p = pieza(de, i);
			int vez = marca(i).getIntOr(VEZ, 0);
			if (p == null || p.objeto == null && vez >= p.vez) {
				limpiar(i);
			} else if (vez < p.vez || !de.equals(j.getUUID())) {
				lleva.setItem(n, ItemStack.EMPTY);
				Mochila.vaciar(i, x -> Baul.entregar(j, x));
				despedir(j, i, de, vez < p.vez);
			} else {
				renombrar(i, j);
				apuntar(de, p, i, false);
			}
		}
	}

	/** Antes de exponerla: apunta cómo está, y solo vale esta. */
	static void renovar(ServerPlayer j, ItemStack i) {
		Parcelas.cambiar(j.getUUID(), c -> {
			Pieza p = c.personales.get(numero(i));
			marcar(i, j, numero(i), ++p.vez);
			p.apuntar(foto(i));
		});
	}

	private static void apuntar(UUID de, Pieza p, ItemStack i, boolean exacto) {
		ItemStack foto = foto(i), antes = p.visto();
		if (ItemStack.matches(foto, antes)) {
			return;
		}
		ItemStack igual = foto.copy();
		igual.setDamageValue(antes.getDamageValue());
		if (!exacto && ItemStack.matches(igual, antes) && Math.abs(foto.getDamageValue() - antes.getDamageValue()) < foto.getMaxDamage() / APUNTE) {
			return;
		}
		Parcelas.cambiar(de, c -> p.apuntar(foto));
	}

	private static void despedir(ServerPlayer j, ItemStack i, UUID de, boolean repetida) {
		boolean mochila = Mochila.es(i);
		String tienda = mochila ? "Sastrería" : "Armería", orden = mochila ? "/sastreria" : "/armeria";
		Consumer<String> decir = t -> j.sendSystemMessage(Texto.aviso("").append(i.getHoverName().copy()).append(Texto.de(t)));
		if (repetida) {
			decir.accept(" &fha desaparecido: " + (de.equals(j.getUUID()) ? "ya recuperaste otra" : "su dueño ya ha recuperado otra") + " en la " + tienda + "." + (mochila ? " Te quedas con lo que llevaba dentro." : ""));
			return;
		}
		decir.accept(" &fes de &e" + Parcelas.nombre(de) + "&f y ha vuelto a la " + tienda + "." + (mochila ? " Te quedas con lo que llevaba dentro." : ""));
		ServerPlayer suyo = CalvosCraft.servidor().getPlayerList().getPlayer(de);
		if (suyo != null) {
			suyo.sendSystemMessage(Texto.aviso("").append(i.getHoverName().copy()).append(Texto.de(" &fha vuelto a la " + tienda + " y puedes recuperarla allí. ")).append(Texto.boton("&e[Ir a la " + tienda + "]", orden, "&7Una flecha te guía hasta allí")));
		}
	}

	/** Antes de perder de vista la que lleva, para que la tienda sepa cómo estaba. */
	public static void soltar(ServerPlayer j, ItemStack i) {
		UUID de = dueno(i);
		Pieza p = j.getUUID().equals(de) && !anulada(i) ? pieza(de, i) : null;
		if (p != null && p.objeto != null) {
			apuntar(de, p, i, true);
		}
	}

	/** Lo mismo con las que lleva, al morir o al salir. */
	public static void soltar(ServerPlayer j) {
		if (Armas.lleva(j) || j.isDeadOrDying()) {
			j.getInventory().forEach(i -> soltar(j, i));
		}
	}

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % REPASO == 0) {
			s.getPlayerList().getPlayers().stream().filter(Armas::lleva).forEach(Personales::repasar);
		}
	}

	/** Cómo se llama en español, en medio de una frase: «espada de diamante». */
	static String llamada(ServerPlayer j, ItemStack i) {
		String n = Toldo.nombre(j, i);
		return i.has(DataComponents.CUSTOM_NAME) || n.isEmpty() ? n : Character.toLowerCase(n.charAt(0)) + n.substring(1);
	}

	/** La clave de un objeto, sin el nombre de su mod. */
	static String clave(ItemStack i) {
		return Objects.toString(BuiltInRegistries.ITEM.getKey(i.getItem()).getPath());
	}
}
