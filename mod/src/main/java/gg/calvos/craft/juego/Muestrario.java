package gg.calvos.craft.juego;

import eu.pb4.polymer.core.api.item.PolymerCreativeModeTabUtils;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.red.MuestrarioPayload;
import gg.calvos.craft.red.MuestrarioPayload.Grupo;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Los objetos de la ciudad en el modo creativo: armas, instrumentos, juguetes, gorros, mochilas, comida y las fotos de cada uno.
 * Son copias de adorno: se colocan en la parcela (ver {@link Expositor}) y no hacen nada más. No llevan dueño ni ninguna de las marcas del objeto de verdad, así que ni valen en las tiendas ni cuentan como suyos.
 * En supervivencia no existen: al salir del modo se va el inventario de creativo entero, y a quien cambia con /gamemode se le retiran.
 */
public final class Muestrario {
	private static final String MARCA = "calvoscraft_muestra";
	private static final int CADA = 20;

	/** @param corriente el objeto de Minecraft que más se le parece, para quien no ve los dibujos @param espada si se expone con la punta hacia abajo @param tienda dónde se consigue el de verdad @param orden el comando que lleva hasta allí */
	private record Copia(Grupo grupo, ItemStack objeto, Item corriente, boolean espada, String tienda, String orden) {
	}

	private static Map<String, Copia> todas;
	/** A quién se le ha contado ya, desde que entró al servidor, qué hay en el menú y qué son las copias. */
	private static final Set<UUID> SABE_MENU = new HashSet<>(), SABE_COPIAS = new HashSet<>();
	/** Lo último que se le ha enviado a cada uno: cuántas fotos tenía y cuál era la última. */
	private static final Map<UUID, Integer> ENVIADO = new HashMap<>();
	/** Cuándo hizo cada uno el último clic en un bloque con una copia. */
	private static final Map<UUID, Integer> CLIC = new HashMap<>();

	private Muestrario() {
	}

	// --- El catálogo ----------------------------------------------------------------------------------------

	private static Map<String, Copia> todas() {
		if (todas == null) {
			Map<String, Copia> m = new LinkedHashMap<>();
			Stream.concat(Armas.TODAS.stream(), Armas.ESCUDOS.stream()).filter(a -> a.como() == null).forEach(a ->
				poner(m, "arma/" + a.clave(), new Copia(Grupo.ARMAS, copia(Armas.muestra(a), a.que()), a.tipo().base, a.tipo() == Armas.Tipo.ESPADA, "la Armería", "/arsenal")));
			for (Aspectos.Hueco h : Aspectos.HUECOS) {
				h.aspectos().forEach(a -> {
					ItemStack i = Aspectos.muestra(a);
					i.set(DataComponents.ITEM_NAME, Texto.de("&f" + a.nombre() + (a.material() == null || a.exclusivo() ? "" : " de " + a.material().nombre)));
					poner(m, "aspecto/" + a.clave(), new Copia(Grupo.ASPECTOS, copia(i, a.que()), h.arma(), a.tipo() == Armas.Tipo.ESPADA, "la Armería", "/arsenal"));
				});
			}
			for (Feria.Objeto o : Feria.TODOS) {
				if (o.como() == null) {
					boolean toca = o.clase() == Feria.Clase.INSTRUMENTO;
					ItemStack i = con(o.modelo(), o.rareza().color + o.nombre());
					poner(m, "feria/" + o.clave(), new Copia(toca ? Grupo.INSTRUMENTOS : Grupo.JUGUETES, copia(i, null), toca ? Items.NOTE_BLOCK : Items.FIREWORK_ROCKET, false, toca ? "Musicalvos" : o.clase() == Feria.Clase.ESPALDA ? "la Sastrería" : "el Bazar", toca ? "/instrumentos" : o.clase() == Feria.Clase.ESPALDA ? "/sastreria" : "/bazar"));
				}
			}
			for (Premios.Premio p : Premios.gorros()) {
				ItemStack i = p.icono().get();
				poner(m, i.get(DataComponents.ITEM_MODEL).getPath(), new Copia(Grupo.GORROS, copia(i, "Clic derecho para ponértelo"), Items.LEATHER_HELMET, false, "la Calvomática", "/calvomatica"));
			}
			for (String estilo : Mochila.ESTILOS.keySet()) {
				for (String color : Mochila.COLORES.keySet()) {
					Mochila.Aspecto a = new Mochila.Aspecto(estilo, 1, color);
					ItemStack i = con("calvoscraft:" + a.modelo(), "&fMochila " + Mochila.ESTILOS.get(estilo).toLowerCase() + " · " + color);
					i.set(DataComponents.CUSTOM_MODEL_DATA, Mochila.tinte(a.tela()));
					poner(m, "mochila/" + estilo + "_" + color, new Copia(Grupo.GORROS, copia(i, null), Items.BUNDLE, false, "la Sastrería", "/sastreria"));
				}
			}
			Comida.platos().forEach((clave, plato) -> poner(m, "plato/" + clave, new Copia(Grupo.CIUDAD, plato.is(Items.CAKE) ? plato : copia(plato, null), plato.is(Items.PAPER) ? Items.PUMPKIN_PIE : plato.getItem(), false, "Pizza Calva", "/comida")));
			BEBIDAS.forEach((clave, nombre) -> {
				// Las de la barra del Casino llegan con ella: las que aún no tienen dibujo no salen.
				String modelo = Stream.of("consumible/", "barra/").map(d -> d + clave).filter(d -> Muestrario.class.getResource("/assets/calvoscraft/items/" + d + ".json") != null).findFirst().orElse(null);
				if (modelo != null) {
					boolean fiesta = FIESTA.contains(clave);
					poner(m, "bebida/" + clave, new Copia(Grupo.CIUDAD, copia(con("calvoscraft:" + modelo, "&f" + nombre), null), Items.POTION, false, fiesta ? "el Party Club Sahur" : "el Casino", fiesta ? "/fiesta" : "/casino"));
				}
			});
			todas = m;
		}
		return todas;
	}

	private static final Set<String> FIESTA = Set.of("atardecer", "marea", "menta", "rubi");
	/** Lo que se sirve en las barras, con el nombre de su dibujo (generar_fiesta.py y generar_barra.py). */
	private static final Map<String, String> BEBIDAS = new LinkedHashMap<>();

	static {
		String[] l = {"atardecer", "Atardecer", "marea", "Marea Azul", "menta", "Menta Fresca", "rubi", "Rubí", "cana", "Caña", "vino", "Vino tinto", "sidra", "Sidra", "ron", "Ron con hielo", "whisky", "Whisky", "orujo", "Orujo de la casa", "agua", "Vaso de agua",
			"aceitunas", "Aceitunas", "bravas", "Patatas bravas", "croquetas", "Croquetas", "tortilla", "Pincho de tortilla"};
		for (int i = 0; i < l.length; i += 2) {
			BEBIDAS.put(l[i], l[i + 1]);
		}
	}

	private static void poner(Map<String, Copia> m, String clave, Copia c) {
		if (!c.objeto.is(Items.CAKE)) { // La tarta es un bloque: se coloca la de Minecraft.
			CustomData.update(DataComponents.CUSTOM_DATA, c.objeto, t -> t.putString(MARCA, clave));
		}
		m.put(clave, c);
	}

	private static ItemStack con(String modelo, String nombre) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.parse(modelo));
		i.set(DataComponents.ITEM_NAME, Texto.de(nombre));
		return i;
	}

	/** Le deja el dibujo y el nombre, y le quita lo que hace. */
	private static ItemStack copia(ItemStack i, String que) {
		i.setCount(1);
		i.set(DataComponents.MAX_STACK_SIZE, 1);
		i.remove(DataComponents.FOOD);
		i.remove(DataComponents.CONSUMABLE);
		List<Component> l = new ArrayList<>();
		if (que != null) {
			l.add(Botonera.linea("&7" + que));
		}
		l.add(Botonera.linea("&9Copia de adorno para tu parcela"));
		i.set(DataComponents.LORE, new ItemLore(l));
		return i;
	}

	private static String clave(ItemStack i) {
		CustomData d = i.get(DataComponents.CUSTOM_DATA);
		return d == null ? null : d.copyTag().getString(MARCA).orElse(null);
	}

	public static boolean es(ItemStack i) {
		return !i.isEmpty() && clave(i) != null;
	}

	private static Copia de(ItemStack i) {
		String c = clave(i);
		return c == null ? null : todas().get(c);
	}

	static boolean espada(ItemStack i) {
		Copia c = de(i);
		return c != null && c.espada;
	}

	/** Lo que se pone en la mesa: la comida y la bebida. */
	static boolean deMesa(ItemStack i) {
		Copia c = de(i);
		return c != null && c.grupo == Grupo.CIUDAD;
	}

	static Item corriente(ItemStack i) {
		Copia c = de(i);
		return c == null ? Items.PAPER : c.corriente;
	}

	/** Lo que pide el menú creativo, tal como es aquí y no como lo envía el cliente. @return vacío si ya no existe */
	public static ItemStack deVerdad(ItemStack i) {
		Copia c = de(i);
		return c == null ? ItemStack.EMPTY : c.objeto.copy();
	}

	// --- El menú --------------------------------------------------------------------------------------------

	/** Las pestañas de /muebles, para quien no tiene el modpack. Las fotos van aparte: cada uno tiene las suyas. */
	public static void registrar() {
		for (Grupo g : Grupo.values()) {
			if (g != Grupo.FOTOS) {
				PolymerCreativeModeTabUtils.registerPolymerCreativeModeTab(Identifier.fromNamespaceAndPath(CalvosCraft.ID, g.clave()), PolymerCreativeModeTabUtils.builder().title(Component.literal(g.nombre))
					.icon(() -> de(g).isEmpty() ? new ItemStack(Items.PAPER) : icono(g)).displayItems((como, van) -> de(g).forEach(i -> van.accept(i.copy()))).build());
			}
		}
		UseItemCallback.EVENT.register((j, nivel, mano) -> {
			ItemStack i = j.getItemInHand(mano);
			if (!(j instanceof ServerPlayer sp) || mano != InteractionHand.MAIN_HAND || !es(i)) {
				return InteractionResult.PASS;
			}
			// El juego avisa del clic en el bloque y, a continuación, de que se usa el objeto: ya está atendido.
			if (sp.level().getServer().getTickCount() - CLIC.getOrDefault(j.getUUID(), -9) < 2) {
				return InteractionResult.FAIL;
			}
			if (i.has(DataComponents.EQUIPPABLE)) {
				return InteractionResult.PASS;
			}
			alUsar(sp, i);
			return InteractionResult.FAIL;
		});
	}

	private static ItemStack icono(Grupo g) {
		return de(g).stream().filter(i -> g.icono.equals(String.valueOf(i.get(DataComponents.ITEM_MODEL)))).findFirst().orElse(de(g).getFirst()).copy();
	}

	private static List<ItemStack> de(Grupo g) {
		return todas().values().stream().filter(c -> c.grupo == g).map(Copia::objeto).toList();
	}

	/** Al modpack se le envía lo que hay, con las fotos del jugador. Una vez, salvo que se haya hecho otra foto. */
	private static void enviar(ServerPlayer j) {
		List<ItemStack> fotos = Fotomaton.suyas(j);
		int huella = fotos.stream().mapToInt(f -> f.get(DataComponents.MAP_ID).id()).reduce(1, (a, b) -> 31 * a + b);
		if (!ServerPlayNetworking.canSend(j, MuestrarioPayload.TYPE) || Integer.valueOf(huella).equals(ENVIADO.put(j.getUUID(), huella))) {
			return;
		}
		Map<Grupo, List<ItemStack>> van = new EnumMap<>(Grupo.class);
		for (Grupo g : Grupo.values()) {
			van.put(g, g == Grupo.FOTOS ? fotos : de(g));
		}
		ServerPlayNetworking.send(j, new MuestrarioPayload(List.copyOf(van.values())));
	}

	// --- En la parcela --------------------------------------------------------------------------------------

	/** Clic derecho en un bloque con una copia o con una foto suya. @return si era para eso */
	static boolean usar(ServerPlayer j, InteractionHand mano, BlockHitResult golpe) {
		ItemStack i = j.getItemInHand(mano);
		boolean foto = !es(i) && Obra.activa(j) && Fotomaton.suya(j, i);
		if (mano != InteractionHand.MAIN_HAND || !foto && !es(i)) {
			return false;
		}
		CLIC.put(j.getUUID(), j.level().getServer().getTickCount());
		BlockPos p = golpe.getBlockPos();
		int zona = Plano.zona(p.getX(), p.getZ());
		if (!Obra.activa(j) || zona <= 0 || !Parcelas.puede(zona, j.getUUID())) {
			if (foto) {
				return false;
			}
			if (Obra.activa(j)) {
				j.sendSystemMessage(Texto.de("&fSolo se puede colocar dentro de tu parcela"), true);
			} else {
				alUsar(j, i);
			}
			return true;
		}
		// Un cofre, una puerta o un mueble: primero, lo que haga el bloque.
		ServerLevel nivel = j.level();
		BlockState b = nivel.getBlockState(p);
		if (!j.isShiftKeyDown()) {
			InteractionResult r = b.useItemOn(i, nivel, j, mano, golpe);
			if (r.consumesAction() || r instanceof InteractionResult.TryEmptyHandInteraction && b.useWithoutItem(nivel, j, golpe).consumesAction()) {
				return true;
			}
		}
		if (foto) {
			colgar(j, i, golpe);
		} else {
			Expositor.ponerCopia(j, i, golpe);
		}
		return true;
	}

	/** La foto, en su marco, de un clic. */
	private static void colgar(ServerPlayer j, ItemStack foto, BlockHitResult golpe) {
		ServerLevel nivel = j.level();
		BlockPos p = golpe.getBlockPos().relative(golpe.getDirection());
		if (golpe.getDirection().getAxis() == Direction.Axis.Y) {
			j.sendSystemMessage(Texto.de("&fMira a la pared donde quieras colgar la foto"), true);
			return;
		}
		ItemStack marco = new ItemStack(Items.ITEM_FRAME);
		if (marco.useOn(new UseOnContext(nivel, j, InteractionHand.MAIN_HAND, marco, golpe)).consumesAction()) {
			nivel.getEntitiesOfClass(ItemFrame.class, new AABB(p), m -> m.getItem().isEmpty() && m.getDirection() == golpe.getDirection()).stream().findFirst().ifPresent(m -> m.setItem(foto.copyWithCount(1)));
		} else {
			j.sendSystemMessage(Texto.de("&fAquí no cabe. Necesita una pared libre"), true);
		}
	}

	private static void alUsar(ServerPlayer j, ItemStack i) {
		Copia c = de(i);
		if (c == null || !Sesion.iniciada(j)) {
			return;
		}
		j.sendSystemMessage(Texto.info("&fEs una copia de adorno: para colocarla, haz clic derecho en el suelo, una mesa o una pared de tu parcela. El objeto de verdad se consigue en &e" + c.tienda + "&f. ").append(Texto.boton("&e[Cómo llegar]", c.orden, "&7Una flecha te guía hasta allí")));
	}

	// --- Lo que se le cuenta --------------------------------------------------------------------------------

	/** Al empezar a construir. Lo explica una vez por sesión: se entra y se sale del modo solo con andar. */
	static void empezar(ServerPlayer j) {
		enviar(j);
		if (!SABE_MENU.add(j.getUUID())) {
			return;
		}
		String que = "&fEn el modo creativo tienes también los objetos de la ciudad: armas, instrumentos, juguetes, gorros, mochilas, comida y bebida. ";
		MutableComponent m = ServerPlayNetworking.canSend(j, MuestrarioPayload.TYPE) ? Texto.info(que + "Abre tu inventario y pulsa &eCalvosCraft&f.") : Texto.info(que).append(Texto.boton("&a[Ver objetos]", "/muebles", "&7Elige uno y colócalo en tu parcela"));
		j.sendSystemMessage(m);
	}

	/** Al salir, con lo que llevaba en creativo todavía encima. */
	static boolean lleva(ServerPlayer j) {
		Inventory l = j.getInventory();
		return es(j.inventoryMenu.getCarried()) || l.hasAnyMatching(Muestrario::es);
	}

	static void retiradas(ServerPlayer j, boolean devuelto) {
		j.sendSystemMessage(Texto.info("&fLas copias de adorno se han retirado de tu inventario" + (devuelto ? " y has recuperado el que tenías guardado" : "") + ". Las que has colocado siguen en tu parcela."));
	}

	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % CADA != 0) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (j.hasInfiniteMaterials()) {
				enviar(j); // También a los administradores, que entran en creativo por su cuenta.
				if (!SABE_COPIAS.contains(j.getUUID()) && lleva(j)) {
					SABE_COPIAS.add(j.getUUID());
					j.sendSystemMessage(Texto.info("&fLos objetos de la ciudad son aquí copias de adorno: no se usan ni se venden. Para colocarlas, haz clic derecho en el suelo, una mesa o una pared de tu parcela. Al salir del modo creativo se retiran de tu inventario."));
				}
			} else if (lleva(j)) {
				if (es(j.containerMenu.getCarried())) {
					j.containerMenu.setCarried(ItemStack.EMPTY);
				}
				Inventory l = j.getInventory();
				for (int n = 0; n < l.getContainerSize(); n++) {
					if (es(l.getItem(n))) {
						l.setItem(n, ItemStack.EMPTY);
					}
				}
				retiradas(j, false);
			}
		}
	}

	public static void salir(UUID id) {
		SABE_MENU.remove(id);
		SABE_COPIAS.remove(id);
		ENVIADO.remove(id);
		CLIC.remove(id);
	}
}
