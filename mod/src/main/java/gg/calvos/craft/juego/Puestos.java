package gg.calvos.craft.juego;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import gg.calvos.craft.CalvosCraft;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Lo que los jugadores ponen a la venta. Quien compra paga el precio; quien vende cobra un poco menos, y esa diferencia desaparece del juego. */
final class Puestos {
	static final int POR_PAGINA = 26;
	private static final int A_LA_VEZ = 5;
	static final int DIAS = 14;
	private static final int PRECIO_MAXIMO = 50_000;
	/** Todo se guarda en el mismo archivo: una caja llena de libros escritos ocuparía más que el servidor entero. */
	private static final int LETRAS_MAXIMAS = 40_000;
	/** Lo que se queda el mercado, en tanto por ciento. */
	static final int COMISION = 10;

	/** Un objeto a la venta, tal y como se guarda. */
	static final class Venta {
		UUID dueno;
		int precio;
		long dia;
		JsonElement objeto;
		private transient ItemStack visto;
	}

	private record Pendiente(int hueco, ItemStack objeto) {
	}

	/** Lo que cada uno está a punto de poner a la venta, mientras decide el precio. */
	private static final Map<UUID, Pendiente> PENDIENTES = new HashMap<>();

	private Puestos() {
	}

	static void olvidar(UUID id) {
		PENDIENTES.remove(id);
	}

	static com.mojang.serialization.DynamicOps<JsonElement> formato() {
		return CalvosCraft.servidor().registryAccess().createSerializationContext(JsonOps.INSTANCE);
	}

	/** Vacío si es de un mod que ya no está: se conserva guardado, pero no se enseña. */
	static ItemStack objeto(Venta v) {
		if (v.visto == null) {
			v.visto = ItemStack.CODEC.parse(formato(), v.objeto).result().orElse(ItemStack.EMPTY);
		}
		return v.visto;
	}

	static boolean caducada(Venta v) {
		return Economia.hoy() - v.dia >= DIAS;
	}

	/** Las que ve este jugador: primero las suyas, para que las encuentre, y luego las más recientes. */
	private static List<Venta> visibles(UUID quien) {
		List<Venta> todas = Parcelas.ventas().reversed().stream().filter(v -> !objeto(v).isEmpty()).toList();
		return java.util.stream.Stream.concat(
			todas.stream().filter(v -> v.dueno.equals(quien)), todas.stream().filter(v -> !v.dueno.equals(quien) && !caducada(v))
		).toList();
	}

	static boolean hay(UUID quien) {
		return !visibles(quien).isEmpty();
	}

	static int paginas(UUID quien) {
		return Math.max(1, (visibles(quien).size() + POR_PAGINA - 1) / POR_PAGINA);
	}

	static List<Venta> pagina(UUID quien, int n) {
		return visibles(quien).stream().skip((long) n * POR_PAGINA).limit(POR_PAGINA).toList();
	}

	/** Por qué no puede poner nada más a la venta, o null. */
	static String pega(ServerPlayer j) {
		if (!Economia.veterano(j)) {
			return "Disponible tras " + Economia.HORAS + " horas de juego.";
		}
		long mias = Parcelas.ventas().stream().filter(v -> v.dueno.equals(j.getUUID())).count();
		return mias >= A_LA_VEZ ? "Ya tienes " + A_LA_VEZ + " artículos a la venta." : null;
	}

	/** Lo que puede pedir por un lote. Quien es nuevo, lo que puede cobrar en un día. */
	static int maximo(ServerPlayer j) {
		return Antiguedad.cumple(j.getUUID()) ? PRECIO_MAXIMO : Traspasos.DE_NUEVO;
	}

	/** Por qué ese objeto no puede ponerse a la venta, o null. */
	static String noSeVende(ItemStack i) {
		return Recompensas.dueno(i) != null ? "Los premios no se venden."
			: Propio.es(i) || Personales.es(i) ? "Este objeto es solo tuyo y no puede venderse."
			: Prueba.es(i) ? "El instrumento que pruebas es de la tienda y no puede venderse."
			: ObjetoBase.es(i) ? "Este objeto pertenece a tu base y no puede venderse."
			: Paqueteria.personal(i) ? "Saca antes los premios y los objetos de tu base." : null;
	}

	static void pedirPrecio(ServerPlayer j, int hueco) {
		ItemStack i = j.getInventory().getItem(hueco);
		String impide = noSeVende(i);
		if (impide != null) {
			Mercado.abrirPuestos(j, impide);
		} else if (!i.isEmpty()) {
			PENDIENTES.put(j.getUUID(), new Pendiente(hueco, i.copy()));
			Ventanas.precio(j, i, null);
		}
	}

	static void poner(ServerPlayer j, String texto) {
		Pendiente p = PENDIENTES.get(j.getUUID());
		if (p == null || Obra.impideVender(j)) {
			return;
		}
		int precio;
		try {
			precio = Integer.parseInt(texto.strip());
		} catch (NumberFormatException e) {
			precio = 0;
		}
		if (precio < 1 || precio > maximo(j)) {
			Ventanas.precio(j, p.objeto, "Escribe un número entre 1 y " + maximo(j) + ".");
			return;
		}
		PENDIENTES.remove(j.getUUID());
		ItemStack ahora = j.getInventory().getItem(p.hueco);
		if (!Proteccion.ciudad(j) || pega(j) != null || !ItemStack.matches(ahora, p.objeto)) {
			j.sendSystemMessage(Texto.aviso("&cNo se ha podido poner a la venta. Inténtalo de nuevo."));
			return;
		}
		JsonElement guardado = ItemStack.CODEC.encodeStart(formato(), p.objeto).getOrThrow();
		if (guardado.toString().length() > LETRAS_MAXIMAS) {
			j.sendSystemMessage(Texto.aviso("&cEl contenido es demasiado grande. Vende los objetos por separado."));
			return;
		}
		Venta v = new Venta();
		v.dueno = j.getUUID();
		v.precio = precio;
		v.dia = Economia.hoy();
		v.objeto = guardado;
		j.getInventory().setItem(p.hueco, ItemStack.EMPTY);
		Parcelas.ventas().add(v);
		Parcelas.guardar();
		Mercado.asentar(j);
		Compras.sonar(j, true);
		Mercado.abrirPuestos(j, "Artículo puesto a la venta.");
	}

	static String retirar(ServerPlayer j, Venta v) {
		if (Mercado.lleno(j)) {
			return Compras.lleno(j);
		}
		if (!Parcelas.ventas().remove(v)) {
			return "Ese artículo ya se ha vendido.";
		}
		Parcelas.guardar();
		j.getInventory().add(objeto(v).copy());
		Mercado.asentar(j);
		return "Artículo devuelto.";
	}

	/** Por qué no puede comprarlo, o null. Se mira también antes de pedirle que confirme. */
	static String impide(ServerPlayer j, Venta v) {
		if (!Economia.veterano(j)) {
			return "Disponible tras " + Economia.HORAS + " horas de juego.";
		}
		if (v.precio > Parcelas.cuenta(j.getUUID()).monedas) {
			return Compras.faltan(j, v.precio);
		}
		String impide = Traspasos.impidePagar(j.getUUID(), v.precio);
		if (impide != null) {
			return impide;
		}
		int cobra = v.precio - v.precio * COMISION / 100;
		if (Traspasos.impideCobrar(v.dueno, cobra) != null) {
			return cobra > Traspasos.DE_NUEVO ? "El vendedor aún no puede cobrar tanto." : "Podrás comprarlo mañana.";
		}
		return Mercado.lleno(j) ? Compras.lleno(j) : null;
	}

	static String comprar(ServerPlayer j, Venta v) {
		String impide = impide(j, v);
		if (impide != null) {
			return impide;
		}
		int cobra = v.precio - v.precio * COMISION / 100;
		if (!Parcelas.ventas().remove(v)) {
			return "Ese artículo ya se ha vendido.";
		}
		ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(v.dueno);
		Parcelas.anotar("Comisión entre jugadores", cobra - v.precio);
		Parcelas.pagar(j.getUUID(), v.precio, null);
		Traspasos.sale(j.getUUID(), v.precio);
		Traspasos.entra(v.dueno, cobra);
		Traspasos.pagado(j.getUUID(), v.precio);
		Traspasos.cobrado(v.dueno, cobra);
		Parcelas.cambiar(v.dueno, c -> {
			c.monedas += cobra;
			c.ventas += otro == null ? cobra : 0;
		});
		Buzon.dejar(v.dueno, "mercado", j.getGameProfile().name() + " te ha comprado un objeto", Formularios.enEspanol(objeto(v).getHoverName()) + " · ¤" + Texto.numero(cobra), "/monedas");
		if (otro != null) {
			Notificaciones.decir(otro, Notificaciones.Tipo.VENTAS, Texto.aviso("&f" + j.getGameProfile().name() + " ha comprado tu artículo &b").append(objeto(v).getHoverName()).append(Texto.de("&f: &e+¤" + cobra)));
		}
		j.getInventory().add(objeto(v).copy());
		Mercado.asentar(j);
		return Compras.hecha(j, v.precio);
	}
}
