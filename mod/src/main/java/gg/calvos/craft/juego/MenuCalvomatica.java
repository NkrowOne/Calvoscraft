package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.Premios.Capsula;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/** El menú de la Calvomática. El dibujo sale de herramientas/generar_menu_calvomatica.py y las luces, de cliente/LucesMaquina.java. */
final class MenuCalvomatica extends Botonera {
	private static final Lamina LAMINA = new Lamina("menu_calvomatica.json", "calvomatica");
	/** Cada cuánto pasa un premio del escaparate, en ticks. */
	private static final int PASO = 11;
	private static final int ESCAPARATE = 14, TIRAR = 41, CINCO = 43;
	/** Cuántos premios de la cápsula se enseñan debajo. */
	private static final int ENSENA = 27;
	/** Las tres cápsulas, en columna a la izquierda de la máquina. */
	private static final int[] CAPSULAS = {9, 18, 27};
	private static final Item[] ICONOS = {Items.GOLDEN_HELMET, Items.GOAT_HORN, Items.DIAMOND_SWORD};

	private Capsula capsula;
	/** La clave del premio que tiene puesto en su ventana, o null si van pasando; la del que ha tocado en Bedrock, y la del que espera otro clic para canjearse. Valen mientras no cambie de cápsula. */
	private String mira, tocado, armado;
	private int pasos;
	private int siguiente;

	private MenuCalvomatica(int id, Inventory inventario, ServerPlayer j, Capsula capsula) {
		super(id, inventario, j);
		this.capsula = capsula;
		this.pasos = j.getRandom().nextInt(1000);
		this.colocar();
	}

	static void abrir(ServerPlayer j, Capsula capsula) {
		mostrar(j, "", (id, inventario) -> new MenuCalvomatica(id, inventario, j, capsula));
	}

	private static Parcelas.Cuenta cuenta(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID());
	}

	/** Las tiradas gratis son de la clásica. */
	private static boolean gratis(ServerPlayer j, Capsula k) {
		return k == Capsula.CLASICA && cuenta(j).fichas > 0;
	}

	private static int faltan(ServerPlayer j, Capsula k) {
		return gratis(j, k) ? 0 : Math.max(0, k.precio - cuenta(j).monedas);
	}

	/** Lejos de la máquina se ven los premios, pero no se tira. */
	private boolean lejos() {
		return !Calvomatica.junto(this.jugador);
	}

	private void cambiar(Capsula k) {
		this.capsula = k;
		this.mira = this.tocado = this.armado = null;
		this.contestar("");
	}

	@Override
	protected void mirando(String clave) {
		this.mira = clave;
		this.armado = clave.equals(this.armado) ? clave : null;
	}

	@Override
	protected void soltar() {
		super.soltar();
		this.armado = null;
	}

	/** Lo que cuesta en vales. */
	private static int canje(Premios.Premio p) {
		return p.arma() != null ? p.arma().canje() : p.rareza().canje();
	}

	/** Si se puede elegir con los vales que lleva. */
	private static boolean canjeable(Coleccion.Pieza x) {
		return x != null && !x.suya() && x.accion().pregunta() != null;
	}

	/** Lo que se puede hacer con uno que ya tiene, o con los vales si no lo tiene. Con el objeto como esté ahora. */
	private void hacer(String clave, Premios.Premio p) {
		Coleccion.Pieza x = Coleccion.de(this.jugador, p);
		boolean otra = clave.equals(this.armado);
		this.armado = null;
		if (x == null || !x.suya() && !canjeable(x)) {
			this.contestar("");
			return;
		}
		Coleccion.Accion a = x.accion();
		if (a.irse() != null) {
			this.irse(a.irse());
		} else if (a.hacer() == null) {
			this.contestar(a.texto() + ".");
		} else if (a.pregunta() != null && !otra) {
			this.armado = clave;
			this.contestar(a.pregunta());
		} else {
			String dice = a.hacer().apply(this.jugador);
			if (!a.directa()) {
				Compras.sonar(this.jugador, dice != null);
			}
			this.contestar(dice == null ? "" : dice);
		}
	}

	private void escuchar(Premios.Premio p) {
		Feria.oir(this.jugador, p.feria(), Instrumentos.QUIEN);
		this.contestar("Así suena.");
	}

	private static String seguro(ServerPlayer j, Capsula k) {
		int quedan = Calvomatica.SEGURO - Calvomatica.sinOro(cuenta(j), k);
		return quedan <= 1 ? "¡Ultrarraro en la próxima!" : "Ultrarraro en " + quedan + " tiradas";
	}

	private static Component dibujo(ServerPlayer j, Capsula k) {
		Parcelas.Cuenta c = cuenta(j);
		if (!PaqueteRecursos.tiene(j)) {
			return Texto.de("&6&lCalvomática &8· &0¤" + Texto.numero(c.monedas));
		}
		int faltan = faltan(j, k);
		MutableComponent t = Component.empty().append(LAMINA.pieza(LAMINA.datos.get("fondo").getAsString())).append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("capsulas").get(k.ordinal()).getAsString()));
		// Con más de nueve tiradas gratis, el vale se aparta: así el número no toca el borde.
		String vales = c.fichas > 99 ? "99+" : String.valueOf(c.fichas), monedas = c.monedas > 999_999 ? c.monedas / 1_000_000 + " M" : Texto.numero(c.monedas);
		int aparta = (int) Math.max(0, Math.ceil(LAMINA.ancho(vales, 8) - 5));
		if (c.fichas > 0) {
			t.append(LAMINA.pieza(Lamina.mover(-aparta) + LAMINA.datos.get("boleto").getAsString() + Lamina.mover(aparta))).append(LAMINA.escribir("calvomatica_vales", 8, 161 - aparta, vales, 0xE3CFFF));
		}
		boolean cabe = c.fichas == 0 || LAMINA.ancho(monedas, 10) <= 36 - aparta;
		t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("medidor").get(Math.min(20, Calvomatica.sinOro(c, k) * 20 / (Calvomatica.SEGURO - 1))).getAsString()))
			.append(LAMINA.pieza(LAMINA.datos.get(gratis(j, k) ? "gratis" : faltan > 0 ? "falta" : "tirar_" + k.precio).getAsString()))
			.append(LAMINA.escribir(cabe ? "calvomatica_saldo" : "calvomatica_vales", cabe ? 10 : 8, 109, monedas, 0xFFD966))
			.append(LAMINA.centrar("calvomatica_seguro", 6, 133, seguro(j, k), 0xFFDE8A));
		if (faltan == 0) {
			t.append(LAMINA.pieza(LAMINA.datos.get((c.monedas >= k.precio * Calvomatica.SEGUIDAS ? "cinco_encendido_" : "cinco_apagado_") + k.precio).getAsString()));
		} else {
			t.append(LAMINA.centrar("calvomatica_falta", 8.6, 133, "Te faltan ¤" + faltan, 0xC9D5EE));
		}
		List<Premios.Premio> dentro = dentro(k);
		t.append(Pie.rotulo("Premios de esta cápsula", dentro.size() > ENSENA ? "y " + (dentro.size() - ENSENA) + " más" : ""));
		for (int i = 0; i < Math.min(ENSENA, dentro.size()); i++) {
			t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("casillas").get(i / 9).getAsJsonArray().get(dentro.get(i).rareza().ordinal()).getAsString(), 7 + 18 * (i % 9), 18, 0xFFFFFF));
		}
		return t;
	}

	/** Lo que puede salir de esa cápsula, de lo más raro a lo más común. */
	private static List<Premios.Premio> dentro(Capsula k) {
		return Arrays.stream(Premios.Rareza.values()).sorted(Comparator.reverseOrder()).flatMap(r -> Premios.de(k, r).stream()).toList();
	}

	@Override
	protected Component titulo(String frase) {
		return dibujo(this.jugador, this.capsula);
	}

	@Override
	protected void decir(String frase) {
	}

	@Override
	protected int primero() {
		return TIRAR;
	}

	@Override
	protected boolean enVentana() {
		return true;
	}

	/** Con el modpack, su ventana (cliente/CalvomaticaPropia.java). */
	@Override
	protected VentanaDeMenu ventana(String frase) {
		ServerPlayer j = this.jugador;
		Parcelas.Cuenta c = cuenta(j);
		Capsula k = this.capsula;
		int faltan = faltan(j, k), varias = k.precio * Calvomatica.SEGUIDAS;
		boolean lejos = this.lejos();
		VentanaDeMenu v = new VentanaDeMenu(j, "calvomatica", "calvomatica", "Calvomática").dato("monedas", c.monedas).dato("capsula", k.ordinal()).dato("quedan", Calvomatica.SEGURO - Calvomatica.sinOro(c, k)).dato("de", Calvomatica.SEGURO)
			.dato("niveles", niveles(r -> r.nivel)).dato("tintes", niveles(r -> String.valueOf(r.tinte))).dato("pesos", niveles(r -> String.valueOf(r.peso))).dato("vales", niveles(r -> String.valueOf(r.vales)))
			.dato("a0", lejos ? "ORO Ir a la Calvomática" : faltan > 0 ? "GRIS Te faltan ¤" + Texto.numero(faltan) : "ORO " + (gratis(j, k) ? "Usar una tirada gratis" : Compras.rotulo("Tirar", k.precio))).hace("tirar", () -> {
				if (this.lejos()) {
					this.irse(q -> Calvomatica.ir(q, k));
				} else if (faltan(j, k) > 0) {
					this.irse(MenuMonedas::abrir);
				} else {
					this.irse(q -> Calvomatica.tirar(q, k, false));
				}
			})
			.hace("elige", () -> this.contestar("")).hace("coleccion", () -> this.irse(MenuColeccion::abrir)).hace("ayuda", () -> this.irse(VentanaCalvomatica::ayuda));
		if (!frase.isEmpty()) {
			v.dato("dice", frase);
		}
		if (this.mira != null) { // Con el próximo clic llega el que tenga entonces, si tiene alguno.
			v.dato("elegido", this.mira);
			this.mira = null;
		}
		if (!lejos && c.monedas >= varias) {
			v.dato("a1", "OTRO " + Compras.rotulo(Calvomatica.SEGUIDAS + " veces", varias)).hace("varias", () -> this.irse(q -> Calvomatica.tirar(q, k, true)));
		}
		for (Capsula q : Capsula.values()) {
			v.cosa("c" + q.ordinal(), q.nombre, q.que, ItemStack.EMPTY, VentanaDeMenu.marcas("capsula", q.ordinal(), "corto", q.corto, "cuesta", q.precio, "gratis", q == Capsula.CLASICA && c.fichas > 0 ? c.fichas : null), List.of(() -> this.cambiar(q)));
		}
		List<Premios.Premio> dentro = dentro(k);
		for (int n = 0; n < dentro.size(); n++) {
			Premios.Premio p = dentro.get(n);
			ItemStack i = p.icono().get();
			Coleccion.Pieza x = Coleccion.de(j, p);
			boolean suyo = x != null && x.suya(), falta = x != null && !suyo;
			String clave = "p" + n;
			v.cosa(clave, p.nombre(), que(p, i), i, VentanaDeMenu.marcas(
				"nivel", p.rareza().ordinal(), "cada", Premios.cada(k, p.rareza()), "aura", p.aura() == null ? null : p.aura().clave(), "gorro", Premios.esGorro(p) ? i.get(DataComponents.ITEM_MODEL).getPath() : null, "tuyo", suyo ? 1 : null,
				"dura", x == null ? null : 1, "donde", suyo ? x.pie() : null, "b0", this.boton(clave, x), "suena", p.feria() != null && Feria.suena(p.feria()) ? 1 : null, "van", falta ? c.vales : null, "todos", falta ? canje(p) : null
			), List.of(() -> this.hacer(clave, p), () -> this.escuchar(p)));
		}
		return v;
	}

	/** El botón de su ficha, o null si no hay nada que hacer. */
	private String boton(String clave, Coleccion.Pieza x) {
		return x == null || !x.suya() && !canjeable(x) || x.accion().hacer() == null && x.accion().irse() == null ? null : clave.equals(this.armado) ? "VERDE Confirmar" : "OTRO " + x.accion().texto();
	}

	private static String niveles(java.util.function.Function<Premios.Rareza, String> que) {
		return Arrays.stream(Premios.Rareza.values()).map(que).collect(Collectors.joining("/"));
	}

	/** Lo que se dice de él, sin su nivel, que va aparte. De un gorro, sin cómo se pone: aquí lo hace su botón. */
	private static String que(Premios.Premio p, ItemStack i) {
		return p.aura() != null ? p.aura().que() : i.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream().map(Component::getString).filter(l -> !l.isBlank() && !l.startsWith(p.rareza().nivel)).limit(Premios.esGorro(p) ? 1 : 2)
			.map(l -> ".?!".indexOf(l.charAt(l.length() - 1)) < 0 ? l + "." : l).collect(Collectors.joining(" "));
	}

	/** En Bedrock, como en Java: arriba, las tres cápsulas; en el estante, sus premios, cada uno con lo que puede salir, y a un lado, tirar. */
	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		ServerPlayer j = this.jugador;
		Capsula k = this.capsula;
		Aspecto a = Aspecto.taquilla(j, "calvomatica", "Calvomática", frase.isEmpty() ? k.nombre + ": " + seguro(j, k).toLowerCase(Locale.ROOT) : frase);
		for (Capsula q : Capsula.values()) {
			a.pestana(q.corto, q == k, () -> this.cambiar(q));
		}
		a.pestana("Mi colección", false, () -> this.irse(MenuColeccion::abrir)).pestana("Cómo funciona", false, () -> this.irse(VentanaCalvomatica::ayuda));
		Parcelas.Cuenta c = cuenta(j);
		int fichas = c.fichas;
		List<Component> que = new ArrayList<>(List.of(linea("&f" + k.que + ". Toca un premio para verlo."), linea("&7Cada " + Calvomatica.SEGURO + " tiradas de una misma cápsula, un &6ultrarraro &7seguro.")));
		if (k == Capsula.CLASICA && fichas > 0) {
			que.add(linea("&fTienes &d" + fichas + (fichas == 1 ? " tirada gratis" : " tiradas gratis")));
		}
		List<Aspecto.Toque> tirar = this.tirar();
		a.entrada(k.nombre, VentanaCalvomatica.dibujo(k), que, tirar);
		List<Premios.Premio> dentro = dentro(k);
		for (int n = 0; n < dentro.size(); n++) {
			Premios.Premio p = dentro.get(n);
			String clave = "p" + n;
			Premios.Rareza r = p.rareza();
			ItemStack i = p.icono().get();
			String cada = Premios.cada(k, r);
			List<Component> suyo = new ArrayList<>(List.of(linea(r.color + r.nivel + "&f: sale en el " + cada + " de las tiradas")));
			// Su nivel y de dónde sale ya están dichos, y cómo se usa está en su botón o en lo que hace.
			i.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream().filter(l -> !l.getString().isBlank() && !l.getString().startsWith(r.nivel)).limit(Premios.esGorro(p) || p.feria() != null ? 1 : 3).forEach(suyo::add);
			if (i.getCount() > 1) {
				suyo.add(linea("&7Recibes " + i.getCount()));
			}
			Coleccion.Pieza x = Coleccion.de(j, p);
			boolean tiene = x != null && x.suya();
			if (tiene) {
				suyo.addFirst(linea("&a" + x.pie() + "&7. Si se repite, " + Taller.vales(r.vales)));
			} else if (x != null) {
				suyo.add(1, linea(c.vales < canje(p) ? "&7Tienes &e" + c.vales + " de " + Taller.vales(canje(p)) + "&7 para elegirlo" : "&7Tienes &e" + Taller.vales(c.vales)));
			}
			List<Aspecto.Toque> toques = new ArrayList<>(tirar.subList(0, 1)); // Tirar, siempre en el mismo sitio.
			String boton = this.boton(clave, x);
			if (boton != null) {
				toques.add(new Aspecto.Toque(boton.startsWith("VERDE") ? Aspecto.Papel.VERDE : Aspecto.Papel.AZUL, boton.substring(boton.indexOf(' ') + 1), () -> {
					this.tocado = clave;
					this.hacer(clave, p);
				}));
			}
			if (p.feria() != null && Feria.suena(p.feria())) {
				toques.add(new Aspecto.Toque(Aspecto.Papel.AZUL, "Escuchar", () -> {
					this.tocado = clave;
					this.escuchar(p);
				}));
			}
			if (toques.size() == 1) {
				toques.addAll(tirar.subList(1, tirar.size()));
			}
			a.articulo(tiene ? 't' : 'x', tiene ? a.tuyo(x.estado() == Coleccion.Estado.EN_USO) : r.color.replace('&', '§') + cada, p.nombre(), Formularios.imagen(j, i), suyo, toques, clave.equals(this.tocado));
		}
		return a;
	}

	private List<Aspecto.Toque> tirar() {
		Capsula k = this.capsula;
		int faltan = faltan(this.jugador, k), varias = k.precio * Calvomatica.SEGUIDAS;
		List<Aspecto.Toque> l = new ArrayList<>();
		if (this.lejos()) {
			l.add(new Aspecto.Toque(Aspecto.Papel.ORO, "Ir a la Calvomática", () -> this.irse(q -> Calvomatica.ir(q, k))));
			return l;
		}
		if (faltan > 0) {
			l.add(new Aspecto.Toque(Aspecto.Papel.GRIS, "Te faltan ¤" + Texto.numero(faltan), () -> this.irse(MenuMonedas::abrir)));
			return l;
		}
		boolean gratis = gratis(this.jugador, k);
		l.add(new Aspecto.Toque(gratis ? Aspecto.Papel.VERDE : Aspecto.Papel.ORO, gratis ? "Usar una tirada gratis" : Compras.rotulo("Tirar", k.precio), () -> this.irse(q -> Calvomatica.tirar(q, k, false))));
		if (cuenta(this.jugador).monedas >= varias) {
			l.add(new Aspecto.Toque(Aspecto.Papel.AZUL, Compras.rotulo("Tirar " + Calvomatica.SEGUIDAS + " veces", varias), () -> this.irse(q -> Calvomatica.tirar(q, k, true))));
		}
		return l;
	}

	@Override
	protected void rellenar() {
		ServerPlayer j = this.jugador;
		Parcelas.Cuenta c = cuenta(j);
		Capsula k = this.capsula;
		int faltan = faltan(j, k), varias = k.precio * Calvomatica.SEGUIDAS;
		boolean gratis = gratis(j, k);
		if (this.tactil || !this.dibujado) {
			this.getContainer().setItem(this.tactil ? 0 : 4, icono(
				Items.GOLD_INGOT, "&fTienes &e¤" + Texto.numero(c.monedas) + (c.fichas == 0 ? "" : "&f y &d" + c.fichas + (c.fichas == 1 ? " tirada gratis" : " tiradas gratis")), "&6" + k.nombre + " &7· &6" + seguro(j, k)
			));
		} else {
			this.nota(6, 3, icono(Items.GOLD_INGOT, "&e¤" + Texto.numero(c.monedas), c.fichas == 0 ? "&7Ivy te da más cada día" : "&d" + c.fichas + (c.fichas == 1 ? " tirada gratis" : " tiradas gratis")));
			this.nota(23, 4, icono(Items.CLOCK, "&6" + seguro(j, k), "&7La cuenta empieza de nuevo cada vez que consigues uno"));
		}
		for (Capsula q : Capsula.values()) {
			if (this.tactil && q == k) {
				continue;
			}
			int i = q.ordinal();
			this.boton(CAPSULAS[i], 1, 1, icono(ICONOS[i], (q == k ? "&a&l" : "&f&l") + q.nombre, "&7" + q.que, "&e¤" + q.precio), x -> this.cambiar(q), 6, 18 + 19 * i, 18, 18);
		}
		if (!this.tactil) {
			for (int i = 0; i < 4; i++) {
				this.premio(i);
			}
		}
		ItemStack tirar = faltan > 0
			? icono(Items.GOLD_NUGGET, "&fTe faltan &e¤" + faltan, "&7Ivy te da monedas cada día", "&7También puedes vender en el Mercado")
			: con(icono(Items.PAPER, gratis ? "&d&lUsar una tirada gratis" : "&6&l" + Compras.rotulo("Tirar", k.precio)), gratis ? "premio_tirada" : "premio_monedas");
		int alto = this.entero() ? 2 : 1, pie = this.pie();
		boolean dos = this.dibujado && !this.tactil && faltan == 0;
		this.boton(TIRAR, dos ? 2 : this.dibujado ? 4 : 1, alto, faltan > 0 ? tirar : this.callado(tirar), x -> {
			if (faltan(j, k) > 0) {
				this.irse(MenuMonedas::abrir);
			} else {
				this.irse(q -> Calvomatica.tirar(q, k, false));
			}
		}, 93, 92, dos ? 40 : 80, 25);
		if (c.monedas >= varias) {
			this.boton(CINCO, dos ? 2 : 1, alto, this.callado(con(icono(Items.PAPER, "&c&l" + Compras.rotulo("Tirar " + Calvomatica.SEGUIDAS + " veces", varias)), "premio_monedas")), x -> this.irse(q -> Calvomatica.tirar(q, k, true)), 135, 92, 38, 25);
		}
		this.boton(pie, 3, 1, this.callado(icono(Items.CHEST, "&b&lPremios", "&7Todos los que pueden tocar")), x -> this.irse(q -> VentanaCalvomatica.premios(q, k)));
		this.boton(pie + 3, 3, 1, this.callado(icono(Items.BOOK, "&d&lMi colección", "&7Tus gorros, auras y demás premios")), x -> this.irse(MenuColeccion::abrir));
		this.boton(pie + 6, 3, 1, this.callado(icono(Items.KNOWLEDGE_BOOK, "&e&lCómo funciona", "&7Probabilidades y premios repetidos")), x -> this.irse(VentanaCalvomatica::ayuda));
		if (this.entero()) {
			List<Premios.Premio> dentro = dentro(k);
			for (int i = 0; i < Math.min(ENSENA, dentro.size()); i++) {
				this.poner(FICHA + i, suyo(dentro.get(i)));
			}
		}
	}

	private static ItemStack suyo(Premios.Premio p) {
		Premios.Rareza r = p.rareza();
		ItemStack que = p.icono().get();
		que.setCount(1);
		que.set(DataComponents.ITEM_NAME, Texto.de(r.color + p.nombre()));
		que.set(DataComponents.LORE, new ItemLore(List.of(linea("&7" + r.nivel + " · " + r.peso + " %"))));
		return que;
	}

	/** El escaparate: un premio de cada rareza, que va cambiando. */
	private void premio(int i) {
		Premios.Rareza r = Premios.Rareza.values()[i];
		List<Premios.Premio> l = Premios.de(this.capsula, r);
		Premios.Premio p = l.get(this.pasos % l.size());
		this.getContainer().setItem(ESCAPARATE + i, suyo(p));
	}

	@Override
	public void broadcastChanges() {
		if (!this.tactil && this.jugador.containerMenu == this && this.jugador.tickCount % PASO == 0) {
			// Uno cada vez, de izquierda a derecha, como los rodillos de una máquina.
			this.premio(this.siguiente);
			this.siguiente = (this.siguiente + 1) % 4;
			if (this.siguiente == 0) {
				this.pasos++;
			}
		}
		super.broadcastChanges();
	}
}
