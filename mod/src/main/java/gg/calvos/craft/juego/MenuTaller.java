package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * El taller de Roque Yunque. Se empieza con lo que el jugador lleva en la mano, y con un clic en su inventario o en su armadura se cambia. Nada sale de su sitio hasta que paga.
 * Los trabajos están en {@link Forja}; el dibujo sale de herramientas/generar_menu_taller.py.
 */
public final class MenuTaller extends Botonera {
	static final String CLAVE = "taller", QUIEN = "roque";
	private static final Lamina LAMINA = new Lamina("menu_taller.json", "taller");
	private static final int CLARO = 0xF4F7FF, SUAVE = 0xB9C4DA, APAGADO = 0x7C879E, TINTA = 0x3E2608, NINGUNO = -1;
	/** El centro de cada columna, y su borde. */
	private static final int[] CENTRO = {34, 88, 142}, BORDE = {8, 62, 116};
	private static final int ANCHO = 52, YUNQUE = 1, PUESTO = 13, PIEZAS = 4, REPARAR = 18, TARJETAS = 27, REJILLA = 18, PIE = 45, POR_PAGINA = 9;
	/** Un color en el que se graba un nombre. */
	private record Tinta(int color, String icono) {
	}

	private static final Map<String, Tinta> TINTAS = new LinkedHashMap<>();

	static {
		TINTAS.put("blanco", new Tinta(0xFFFFFF, "white_dye"));
		TINTAS.put("dorado", new Tinta(0xFFC83D, "yellow_dye"));
		TINTAS.put("celeste", new Tinta(0x6FC7FF, "light_blue_dye"));
		TINTAS.put("verde", new Tinta(0x7BDC7B, "lime_dye"));
		TINTAS.put("rojo", new Tinta(0xFF6B5E, "red_dye"));
		TINTAS.put("violeta", new Tinta(0xC08BFF, "purple_dye"));
	}

	private enum Pagina {
		TRABAJOS, MEJORAS, VITRINA, ELEGIR
	}

	private record Elegido(int hueco, ItemStack visto) {
	}

	/** Lo que cada uno ha dejado elegido para grabar, mientras escribe el nombre. */
	private static final Map<UUID, Elegido> GRABANDO = new HashMap<>();

	private Pagina pagina;
	/** Dónde lleva lo que está sobre el yunque, y cómo estaba al ponerlo: si cambia, se vuelve a mirar antes de cobrar. */
	private int hueco;
	private ItemStack visto = ItemStack.EMPTY;
	/** Lo que espera el segundo clic. */
	private String pendiente = "";

	private MenuTaller(int id, Inventory inventario, ServerPlayer j, Pagina pagina, int hueco) {
		super(id, inventario, j);
		this.pagina = pagina;
		this.hueco = hueco == NINGUNO ? primero(j) : hueco;
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		String frase = Vecinos.fraseTienda(j, CLAVE);
		abrir(j, Pagina.TRABAJOS, NINGUNO, frase.isEmpty() ? "¿Qué te arreglo?" : frase);
	}

	static void vitrina(ServerPlayer j) {
		abrir(j, Pagina.VITRINA, NINGUNO, "Una pieza al día por persona.");
	}

	private static void abrir(ServerPlayer j, Pagina pagina, int hueco, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j) || Juegos.juega(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		MenuTaller m = new MenuTaller(0, j.getInventory(), j, pagina, hueco);
		mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new MenuTaller(id, inventario, j, pagina, hueco), m.titulo(frase)), frase);
	}

	/** Lo que tiene en la mano; si no se puede trabajar, lo más gastado de lo que lleva encima. */
	private static int primero(ServerPlayer j) {
		Inventory inv = j.getInventory();
		if (Forja.vale(inv.getSelectedItem())) {
			return inv.getSelectedSlot();
		}
		return IntStream.rangeClosed(0, Inventory.SLOT_OFFHAND).filter(n -> Forja.vale(inv.getItem(n))).boxed()
			.max(java.util.Comparator.comparingDouble(n -> inv.getItem(n).getDamageValue() / (double) inv.getItem(n).getMaxDamage())).orElse(NINGUNO);
	}

	@Override
	protected boolean inventario() {
		return true;
	}

	@Override
	public boolean stillValid(net.minecraft.world.entity.player.Player quien) {
		return super.stillValid(quien) && Proteccion.ciudad(this.jugador) && !Obra.activa(this.jugador);
	}

	private ItemStack objeto() {
		return this.hueco == NINGUNO ? ItemStack.EMPTY : this.jugador.getInventory().getItem(this.hueco);
	}

	private boolean paga(int cuanto) {
		return Parcelas.cuenta(this.jugador.getUUID()).monedas >= cuanto;
	}

	private int vales() {
		return Parcelas.cuenta(this.jugador.getUUID()).arreglos;
	}

	// --- Los botones --------------------------------------------------------------------------------------------------

	@Override
	protected void rellenar() {
		if (!Forja.vale(this.objeto())) {
			this.hueco = NINGUNO;
		}
		this.visto = this.objeto().copy();
		switch (this.pagina) {
			case TRABAJOS -> this.trabajos();
			case MEJORAS -> this.mejoras();
			case VITRINA -> this.laVitrina();
			case ELEGIR -> this.eleccion();
		}
	}

	private void ir(Pagina p, String frase) {
		this.pagina = p;
		this.pendiente = "";
		this.contestar(frase);
	}

	/** Hace el trabajo si sobre el yunque sigue lo mismo que se veía. */
	private void hacer(Consumer<ItemStack> trabajo) {
		ItemStack i = this.objeto();
		if (i.isEmpty() || !ItemStack.isSameItemSameComponents(i, this.visto)) {
			this.pendiente = "";
			this.contestar(i.isEmpty() ? "Elige antes un objeto de tu inventario." : "Ha cambiado. Míralo otra vez.");
			return;
		}
		trabajo.accept(i);
	}

	/** @return si ya era el segundo clic; el primero deja escrito lo que va a pasar */
	private boolean confirmado(String que, String aviso) {
		if (this.pendiente.equals(que)) {
			this.pendiente = "";
			return true;
		}
		this.pendiente = que;
		this.contestar(aviso);
		return false;
	}

	private void elegir(int hueco) {
		ItemStack i = this.jugador.getInventory().getItem(hueco);
		this.pendiente = "";
		if (!Forja.vale(i)) {
			this.contestar(i.isEmpty() ? "Ahí no llevas nada." : "Solo armas, herramientas y armaduras.");
			return;
		}
		this.hueco = hueco;
		if (this.pagina != Pagina.MEJORAS) {
			this.pagina = Pagina.TRABAJOS;
		}
		this.contestar(i.isDamaged() ? "A ver qué le has hecho." : "Bonita pieza.");
	}

	@Override
	protected Consumer<ServerPlayer> propio(int hueco) {
		return this.slots.get(hueco).container instanceof Inventory && this.slots.get(hueco).hasItem() ? j -> this.elegir(this.slots.get(hueco).getContainerSlot()) : null;
	}

	/** Lo que está sobre el yunque y la armadura que lleva puesta. */
	private void sobreElYunque() {
		ItemStack i = this.objeto();
		if (!i.isEmpty()) {
			this.getContainer().setItem(YUNQUE, i.copy());
		} else if (!this.dibujado) {
			this.getContainer().setItem(YUNQUE, icono(Items.ANVIL, "&fElige un objeto", "&7Haz clic en un arma, una herramienta", "&7o una armadura de tu inventario"));
		}
		if (this.tactil) {
			return;
		}
		for (int k = 0; k < PIEZAS; k++) {
			int suyo = 39 - k;
			ItemStack p = this.jugador.getInventory().getItem(suyo);
			if (!p.isEmpty()) {
				this.escaparate(PUESTO + k, p, List.of(linea("&eHaz clic para ponerla en el yunque")), j -> this.elegir(suyo));
			}
		}
	}

	private void trabajos() {
		this.sobreElYunque();
		ItemStack i = this.objeto();
		int cuesta = Forja.arreglo(i), equipo = Forja.equipo(this.jugador);
		boolean gratis = this.vales() > 0;
		if (!this.tactil || cuesta > 0) {
			this.boton(REPARAR, 9, 1, icono(Items.ANVIL, cuesta == 0 ? "&7Reparar" : gratis ? "&fReparar gratis" : "&fReparar por ¤" + Texto.numero(cuesta), cuesta == 0 ? "&7No hace falta" : gratis ? "&7Te quedan " + this.vales() : "&7Quedará como nuevo"),
				j -> this.hacer(q -> this.contestar(Forja.reparar(j, q))), 8, 54.6, 160, 15.6);
		}
		List<ItemStack> sale = Forja.desguace(i);
		this.tarjeta(0, Items.ENCHANTED_BOOK, "Mejorar", "Sube el nivel de sus encantamientos o ponle otros", !i.isEmpty(), j -> this.hacer(q -> this.ir(Pagina.MEJORAS, "Elige un encantamiento.")));
		this.tarjeta(1, Items.NAME_TAG, "Grabar nombre", "Ponle el nombre que quieras por ¤" + Forja.GRABADO, !i.isEmpty(), j -> this.hacer(q -> this.preguntarNombre()));
		this.tarjeta(2, Items.GRINDSTONE, "Desguazar", sale.isEmpty() ? "No se aprovecha nada" : "Recibes " + Forja.escribir(sale), !sale.isEmpty(), j -> this.hacer(q -> this.desguazar()));
		if (!this.tactil || equipo > 0) {
			this.boton(PIE, 6, 1, icono(Items.IRON_CHESTPLATE, equipo == 0 ? "&7Reparar el equipo" : "&fReparar el equipo por ¤" + Texto.numero(equipo), equipo == 0 ? "&7Está como nuevo" : "&7Tu armadura y tu barra de objetos"), j -> {
				int ahora = Forja.equipo(j);
				if (ahora == 0 || this.confirmado("equipo" + ahora, "Otro clic y lo reparo por ¤" + Texto.numero(ahora) + ".")) {
					this.contestar(Forja.repararEquipo(j));
				}
			}, 8, 108, 106, 14.6);
		}
		this.boton(PIE + 6, 3, 1, icono(Items.DIAMOND_SWORD, "&fVitrina del día", "&7Tres piezas encantadas, distintas cada día"), j -> this.ir(Pagina.VITRINA, Forja.vendida(j) ? "Mañana tendré otras tres." : "Una pieza al día por persona."), 116, 108, ANCHO, 14.6);
		if (this.tactil) {
			this.boton(17, 1, 1, icono(Items.CHEST, "&fElegir otro objeto", "&7De los que llevas encima"), j -> this.ir(Pagina.ELEGIR, "¿Qué ponemos en el yunque?"));
		}
	}

	private void tarjeta(int k, Item icono, String nombre, String nota, boolean viva, Consumer<ServerPlayer> accion) {
		if (this.tactil && !viva) {
			return;
		}
		ItemStack i = icono(icono, (viva ? "&f" : "&7") + nombre, "&7" + nota);
		this.boton(TARJETAS + 3 * k, 3, 2, i, accion, BORDE[k], 72, ANCHO, 34.4);
		this.icono(TARJETAS + 3 * k + 1, i);
	}

	private void desguazar() {
		List<ItemStack> sale = Forja.desguace(this.objeto());
		if (this.confirmado("desguazar", "Lo pierdes y recibes " + Forja.escribir(sale) + ". ¿Seguro?")) {
			this.contestar(Forja.desguazar(this.jugador, this.hueco));
		}
	}

	private void volver(Pagina a) {
		this.boton(PIE, 3, 1, icono(Items.ARROW, "&fVolver"), j -> this.ir(a, "Tú dirás."), 8, 108, ANCHO, 14.6);
	}

	private List<Forja.Mejora> lista() {
		return this.objeto().isEmpty() ? List.of() : Forja.mejoras(this.objeto()).stream().limit(POR_PAGINA).toList();
	}

	private static String clave(Forja.Mejora m) {
		return "mejora " + m.siguiente();
	}

	private void mejoras() {
		this.sobreElYunque();
		List<Forja.Mejora> l = this.lista();
		for (int n = 0; n < l.size(); n++) {
			Forja.Mejora m = l.get(n);
			int k = n % 3, f = n / 3;
			boolean tope = m.precio() == 0;
			this.boton(REJILLA + 9 * f + 3 * k, 3, 1, icono(tope ? Items.BOOK : Items.ENCHANTED_BOOK, (tope ? "&7" : "&f") + m.siguiente(), tope ? "&7Al máximo" : (this.paga(m.precio()) ? "&e" : "&c") + "¤" + Texto.numero(m.precio())), j -> {
				if (tope) {
					this.contestar("Más no puedo subirlo.");
				} else if (!this.paga(m.precio())) {
					this.pendiente = "";
					this.contestar("Te faltan ¤" + Texto.numero(m.precio() - Parcelas.cuenta(j.getUUID()).monedas) + ".");
				} else if (this.confirmado(clave(m), "Otro clic: " + m.siguiente() + " por ¤" + Texto.numero(m.precio()) + ".")) {
					this.hacer(q -> this.contestar(Forja.mejorar(j, q, m)));
				}
			}, BORDE[k], 54.6 + 18 * f, ANCHO, 16.4);
		}
		this.volver(Pagina.TRABAJOS);
	}

	private void laVitrina() {
		List<Forja.Pieza> l = Forja.expuestas();
		boolean ya = Forja.vendida(this.jugador);
		for (int k = 0; k < l.size(); k++) {
			Forja.Pieza p = l.get(k);
			ItemStack i = p.hacer();
			String nombre = (ya ? "&7" : "&f") + p.nombre();
			ItemStack boton = icono(p.item(), nombre, "&7" + String.join(", ", p.conEncantos()), ya ? "&7Hoy ya te has llevado una" : (this.paga(p.precio()) ? "&e" : "&c") + "¤" + Texto.numero(p.precio()));
			boton.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			Consumer<ServerPlayer> comprar = j -> {
				if (ya || !this.paga(p.precio()) || this.confirmado("pieza " + p.nombre() + Forja.hoy(), "Otro clic y es tuya por ¤" + Texto.numero(p.precio()) + ".")) {
					this.contestar(Forja.comprar(j, p));
				}
			};
			if (!this.tactil) {
				this.boton(3 * k, 3, 5, boton, comprar, BORDE[k], 18, ANCHO, 87.4);
				this.icono(3 * k + 10, i);
			} else {
				this.boton(3 * k, 1, 1, boton, comprar);
			}
		}
		this.volver(Pagina.TRABAJOS);
	}

	/** En un móvil no se puede tocar el inventario: se elige de una lista. */
	private void eleccion() {
		int n = 0;
		for (int h = 0; h <= Inventory.SLOT_OFFHAND && n < PIE; h++) {
			ItemStack i = this.jugador.getInventory().getItem(h);
			if (Forja.vale(i)) {
				int suyo = h;
				ItemStack b = i.copy();
				b.set(DataComponents.LORE, new ItemLore(List.of(linea("&7" + Texto.numero(i.getMaxDamage() - i.getDamageValue()) + " de " + Texto.numero(i.getMaxDamage())))));
				this.getContainer().setItem(n, b);
				this.acciones.put(n++, j -> this.elegir(suyo));
			}
		}
		this.volver(Pagina.TRABAJOS);
	}

	// --- Grabar un nombre ---------------------------------------------------------------------------------------------

	private void preguntarNombre() {
		GRABANDO.put(this.jugador.getUUID(), new Elegido(this.hueco, this.visto));
		this.irse(j -> preguntarNombre(j, null));
	}

	private static void preguntarNombre(ServerPlayer j, String aviso) {
		Elegido e = GRABANDO.get(j.getUUID());
		boolean tiene = e.visto.has(DataComponents.CUSTOM_NAME);
		List<ActionButton> l = new ArrayList<>();
		TINTAS.forEach((color, tinta) -> l.add(Ventanas.boton(tinta.icono, Character.toUpperCase(color.charAt(0)) + color.substring(1), null, 160, Ventanas.plantilla("taller grabar " + color + " $(nombre)"))));
		if (tiene) {
			l.add(Ventanas.boton("grindstone", "&fQuitar el nombre", "&7Es gratis", 160, Ventanas.orden("/taller borrar")));
		}
		if (e.hueco == j.getInventory().getSelectedSlot() && Armas.de(Armas.puesto(e.visto)) != null && Armas.dueno(e.visto) == null) {
			l.add(Ventanas.boton("grindstone", "&fQuitar el aspecto", "&7Es gratis", 160, Ventanas.orden("/taller quitar")));
		}
		List<net.minecraft.server.dialog.body.DialogBody> cuerpo = new ArrayList<>();
		if (aviso != null) {
			cuerpo.add(Ventanas.texto("&c" + aviso));
		}
		cuerpo.add(Ventanas.ficha(e.visto.copy(), "&fEscribe el nombre y elige su color. Cuesta &e¤" + Forja.GRABADO + "&f."));
		Ventanas.abrir(j, "&6&lGrabar un nombre", true, DialogAction.CLOSE, cuerpo, List.of(Ventanas.campo("nombre", "Nombre", Forja.LARGO)), l, Ventanas.boton("Volver", null, 120, Ventanas.orden("/taller")), 2);
	}

	/** @param color el de su botón; null para quitar el nombre */
	static void grabar(ServerPlayer j, String color, String nombre) {
		Elegido e = GRABANDO.get(j.getUUID());
		if (e == null || !Mostrador.aMano(j, CLAVE) || color != null && !TINTAS.containsKey(color)) {
			Mostrador.guiar(j, CLAVE);
			return;
		}
		ItemStack i = j.getInventory().getItem(e.hueco);
		if (!ItemStack.isSameItemSameComponents(i, e.visto)) {
			abrir(j, Pagina.TRABAJOS, NINGUNO, "Ha cambiado. Elígelo otra vez.");
			return;
		}
		int tenia = Parcelas.cuenta(j.getUUID()).monedas;
		String dice = Forja.grabar(j, i, nombre, color == null ? null : TINTAS.get(color).color);
		if (color != null && Parcelas.cuenta(j.getUUID()).monedas == tenia) {
			preguntarNombre(j, dice);
			return;
		}
		abrir(j, Pagina.TRABAJOS, e.hueco, dice);
		GRABANDO.remove(j.getUUID());
	}

	public static void salir(UUID id) {
		GRABANDO.remove(id);
	}

	// --- El dibujo ----------------------------------------------------------------------------------------------------

	@Override
	protected void decir(String frase) {
		this.jugador.sendSystemMessage(Texto.aviso("&fRoque: " + frase));
	}

	private static MutableComponent arte(JsonObject de, String cual) {
		return LAMINA.pieza(de.get(cual).getAsString());
	}

	private static MutableComponent arte(JsonArray de, int cual) {
		return LAMINA.pieza(de.get(cual).getAsString());
	}

	@Override
	protected Component titulo(String frase) {
		if (!this.dibujado || this.tactil) {
			return Texto.de(this.tactil ? "&lTaller" : "&0&lTaller");
		}
		MutableComponent t = Toldo.cabecera(this.jugador, CLAVE, "Taller", frase);
		switch (this.pagina) {
			case VITRINA -> this.dibujarVitrina(t);
			case MEJORAS -> this.dibujarMejoras(t);
			default -> this.dibujarTrabajos(t);
		}
		return t;
	}

	private void dibujarObjeto(MutableComponent t) {
		JsonObject d = LAMINA.datos;
		t.append(arte(d, "objeto"));
		ItemStack i = this.objeto();
		if (i.isEmpty()) {
			t.append(LAMINA.escribir("taller_nombre_chico", 6.4, 62, "Elige un objeto", CLARO)).append(LAMINA.escribir("taller_uso", 5.6, 62, "Haz clic en tu inventario", SUAVE));
		} else {
			int queda = i.getMaxDamage() - i.getDamageValue();
			// El nombre lo traduce cada cliente: aquí va el oficio que se le hace, y el objeto lleva el suyo al pasar por encima.
			String estado = !i.isDamaged() ? "Como nuevo" : queda * 4 > i.getMaxDamage() * 3 ? "Poco gastado" : queda * 4 > i.getMaxDamage() ? "Gastado" : "A punto de romperse";
			t.append(LAMINA.escribir("taller_nombre", 8, 62, estado, CLARO)).append(arte(d.getAsJsonArray("barra"), Math.clamp(Math.round(20F * queda / i.getMaxDamage()), 1, 20)))
				.append(LAMINA.escribir("taller_uso", 5.6, 118, Texto.numero(queda) + " de " + Texto.numero(i.getMaxDamage()), SUAVE));
		}
		for (int k = 0; k < PIEZAS; k++) {
			if (this.jugador.getInventory().getItem(39 - k).isEmpty()) {
				t.append(arte(d.getAsJsonArray("puesto"), k));
			}
		}
	}

	private void dibujarTrabajos(MutableComponent t) {
		JsonObject d = LAMINA.datos;
		this.dibujarObjeto(t);
		ItemStack i = this.objeto();
		int cuesta = Forja.arreglo(i), equipo = Forja.equipo(this.jugador);
		boolean gratis = this.vales() > 0;
		t.append(arte(d.getAsJsonObject("reparar"), cuesta > 0 ? "oro" : "gris"))
			.append(LAMINA.centrar("taller_reparar", 8.4, 88, i.isEmpty() ? "Reparar" : cuesta == 0 ? "No necesita reparación" : gratis ? "Reparar gratis" : "Reparar por ¤" + Texto.numero(cuesta), cuesta > 0 ? TINTA : APAGADO));
		List<ItemStack> sale = Forja.desguace(i);
		boolean[] vivas = {!i.isEmpty(), !i.isEmpty(), !sale.isEmpty()};
		String[] nombres = {"Mejorar", "Grabar nombre", "Desguazar"}, notas = {"Encantamientos", "¤" + Forja.GRABADO, sale.isEmpty() ? "" : "Recuperar piezas"};
		for (int k = 0; k < 3; k++) {
			t.append(arte(d.getAsJsonArray("tarjetas").get(k).getAsJsonObject(), vivas[k] ? "viva" : "gris")).append(LAMINA.centrar("taller_tarjeta", 6.8, CENTRO[k], nombres[k], vivas[k] ? CLARO : APAGADO));
			if (vivas[k]) {
				t.append(LAMINA.centrar("taller_precio", 6.4, CENTRO[k], notas[k], SUAVE));
			}
		}
		t.append(arte(d.getAsJsonObject("equipo"), equipo > 0 ? "acero" : "gris")).append(LAMINA.centrar("taller_pie", 7, 61, equipo > 0 ? "Reparar el equipo por ¤" + Texto.numero(equipo) : "Tu equipo está como nuevo", equipo > 0 ? CLARO : APAGADO))
			.append(arte(d, "vitrina")).append(LAMINA.centrar("taller_pie", 7, 142, "Vitrina del día", CLARO));
	}

	private static void dibujarVolver(MutableComponent t) {
		t.append(arte(LAMINA.datos, "volver")).append(LAMINA.centrar("taller_pie", 7, 34, "Volver", CLARO));
	}

	private void dibujarMejoras(MutableComponent t) {
		this.dibujarObjeto(t);
		List<Forja.Mejora> l = this.lista();
		for (int n = 0; n < l.size(); n++) {
			Forja.Mejora m = l.get(n);
			int k = n % 3, f = n / 3;
			boolean tope = m.precio() == 0, paga = this.paga(m.precio()), elegida = this.pendiente.equals(clave(m));
			String como = elegida ? "elegida" : tope ? "tope" : paga ? "libre" : "cara";
			boolean cabe = LAMINA.ancho(m.siguiente(), 5.6) <= ANCHO - 5;
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("mejoras").getAsJsonObject(String.valueOf(f)).getAsJsonArray(como).get(k).getAsString()))
				.append(LAMINA.centrar("taller_mejora" + f + (cabe ? "" : "_chica"), cabe ? 5.6 : 4.8, CENTRO[k], m.siguiente(), elegida ? TINTA : tope ? APAGADO : CLARO))
				.append(LAMINA.centrar("taller_coste" + f, 5.6, CENTRO[k], tope ? "Al máximo" : elegida ? "Confirmar" : "¤" + Texto.numero(m.precio()), elegida ? TINTA : tope ? APAGADO : paga ? CLARO : Toldo.GRIS));
		}
		dibujarVolver(t);
	}

	private void dibujarVitrina(MutableComponent t) {
		List<Forja.Pieza> l = Forja.expuestas();
		boolean ya = Forja.vendida(this.jugador);
		for (int k = 0; k < l.size(); k++) {
			Forja.Pieza p = l.get(k);
			t.append(arte(LAMINA.datos.getAsJsonArray("piezas").get(k).getAsJsonObject(), ya ? "vendida" : "libre"));
			List<String> nombre = LAMINA.partir(p.nombre(), 5.8, ANCHO - 6);
			for (int n = 0; n < Math.min(3, nombre.size()); n++) {
				t.append(LAMINA.centrar("taller_pieza" + n, 5.8, CENTRO[k], nombre.get(n), ya ? APAGADO : CLARO));
			}
			List<String> encantos = p.conEncantos();
			for (int n = 0; n < encantos.size(); n++) {
				t.append(LAMINA.centrar("taller_encanto" + n, 5, CENTRO[k], encantos.get(n), ya ? APAGADO : SUAVE));
			}
			t.append(LAMINA.centrar("taller_cuesta", 7, CENTRO[k], ya ? "Mañana, más" : "¤" + Texto.numero(p.precio()), ya ? APAGADO : this.paga(p.precio()) ? CLARO : Toldo.GRIS));
		}
		dibujarVolver(t);
	}
}
