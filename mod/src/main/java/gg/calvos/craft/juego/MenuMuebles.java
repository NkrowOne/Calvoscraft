package gg.calvos.craft.juego;

import gg.calvos.craft.red.MuestrarioPayload.Grupo;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * «Muebles» (/muebles): lo que es gratis en el modo creativo de la parcela y no sale en el inventario de Minecraft, con los apartados y los modelos de las recetas ({@link CatalogoRecetas}).
 * Con el modpack, una ventana con todo a la vez (cliente/MueblesPropios.java). En Bedrock, una vitrina con la foto de cada estancia y, detrás, los objetos de la ciudad, que allí no tienen otro sitio ({@link Muestrario}).
 * Sin el modpack sale el cofre de Polymer.
 */
final class MenuMuebles extends Compras {
	static final String TITULO = "Muebles", BUSCAR = "Buscar un mueble", FIGURA = "cama";
	/** Lo que cabe en el estante de Bedrock, sin el botón de pasar la página. */
	private static final int POR_HOJA = 47, MONTON = 64;

	/** Un apartado. @param icono el objeto que lo representa, como en {@link Ventanas#boton}. @param foto la de su estancia, o null. @param nuestro si son las copias de adorno de la ciudad */
	private record Estante(String nombre, String ayuda, String icono, String foto, boolean nuestro, List<Recetas.Objeto> suyos) {
		List<CatalogoRecetas.Modelo> modelos() {
			// Las copias se llaman como el objeto de verdad: no hay colores que juntar.
			return this.nuestro ? this.suyos.stream().map(o -> new CatalogoRecetas.Modelo(o.nombre(), "", List.of(o), o)).toList() : CatalogoRecetas.modelos(this.suyos);
		}
	}

	private final List<Estante> estantes;
	/** El que se ve, o null: en Bedrock, antes de elegirlo, o el resultado de una búsqueda. */
	private Estante donde;
	private String busca = "";
	private List<CatalogoRecetas.Modelo> lista = List.of();
	private CatalogoRecetas.Modelo modelo;
	private Recetas.Objeto elegido;
	/** En Bedrock, si se están viendo los colores de un modelo, y por qué página va la lista. */
	private boolean colores;
	private int pagina;

	private MenuMuebles(int id, Inventory inventario, ServerPlayer j, String busca) {
		super(id, inventario, j);
		this.estantes = estantes(j);
		if (!busca.isBlank()) {
			this.hallar(busca);
		} else if (this.propia) {
			this.ver(this.estantes.getFirst());
		}
		this.colocar();
	}

	/** @param busca un nombre, o vacío */
	static void abrir(ServerPlayer j, String busca) {
		if (!j.hasInfiniteMaterials()) {
			Obra.sinMuebles(j);
		} else if (!VentanaDeMenu.usa(j) && !Formularios.usa(j) || estantes(j).isEmpty()) {
			Nombres.hacer(j, "polymer creative");
		} else {
			mostrar(j, "", (id, inventario) -> new MenuMuebles(id, inventario, j, busca));
		}
	}

	private static List<Estante> estantes(ServerPlayer j) {
		List<Recetas.Objeto> todo = Recetas.gratis(j);
		List<Estante> l = new ArrayList<>();
		Map<CatalogoRecetas.Apartado, List<Recetas.Objeto>> muebles = CatalogoRecetas.repartidos(todo.stream().filter(o -> Recetas.tema(o.icono()) == Recetas.Tema.MUEBLES).toList());
		muebles.forEach((a, suyos) -> l.add(new Estante(a.nombre, a.ayuda, a.icono, a.foto(), false, suyos)));
		for (Recetas.Tema t : Recetas.Tema.values()) {
			List<Recetas.Objeto> suyos = todo.stream().filter(o -> Recetas.tema(o.icono()) == t).toList();
			if (t != Recetas.Tema.MUEBLES && !suyos.isEmpty()) {
				l.add(new Estante(t.nombre, t.ayuda, t.icono, null, false, suyos));
			}
		}
		if (Formularios.usa(j)) {
			Arrays.stream(Grupo.values()).filter(g -> !Muestrario.de(g).isEmpty()).forEach(g -> l.add(new Estante(g.nombre, "Copias de adorno", g.icono, null, true, Muestrario.de(g).stream().map(i -> Recetas.suelto(j, i)).toList())));
		}
		return l;
	}

	// --- Lo que se ve ------------------------------------------------------------------------------------

	private void ver(Estante e) {
		this.busca = "";
		this.donde = e;
		this.poner(e.modelos());
	}

	private void hallar(String que) {
		this.busca = Escritura.limpio(que.strip());
		this.donde = null;
		this.poner(CatalogoRecetas.modelos(Recetas.buscar(this.estantes.stream().filter(e -> !e.nuestro).flatMap(e -> e.suyos.stream()).toList(), que)));
	}

	private void poner(List<CatalogoRecetas.Modelo> l) {
		this.lista = l;
		this.colores = false;
		this.pagina = 0;
		this.modelo = l.isEmpty() ? null : l.getFirst();
		this.elegido = l.isEmpty() ? null : l.getFirst().muestra();
	}

	private void elegir(CatalogoRecetas.Modelo m, Recetas.Objeto o) {
		this.modelo = m;
		this.elegido = o;
		this.contestar("");
	}

	/** Al inventario. Con él lleno, en el modo creativo Minecraft lo tiraría sin decir nada. */
	private void coger(Recetas.Objeto o, int cuantos) {
		ServerPlayer j = this.jugador;
		if (!j.hasInfiniteMaterials()) { // Ha salido del modo con la ventana abierta.
			this.cerrar();
			Obra.sinMuebles(j);
			return;
		}
		ItemStack i = o.icono().copyWithCount(cuantos);
		if (j.getInventory().getFreeSlot() < 0 && j.getInventory().getSlotWithRemainingSpace(i) < 0) {
			this.contestar(lleno(j));
			return;
		}
		j.getInventory().add(i);
		Misiones.sonar(j, SoundEvents.ITEM_PICKUP, .5F, .9F + .3F * j.getRandom().nextFloat());
		this.contestar(cuantos == 1 ? "Ya está en tu inventario." : "Ya están en tu inventario.");
	}

	private static int monton(Recetas.Objeto o) {
		return Math.min(MONTON, o.icono().getMaxStackSize());
	}

	/** Dónde se ha elegido lo que se mira. */
	private String de(Recetas.Objeto o) {
		return this.estantes.stream().filter(e -> e.suyos.contains(o)).findFirst().map(Estante::nombre).orElse(TITULO);
	}

	// --- Con el modpack ----------------------------------------------------------------------------------

	@Override
	protected boolean enVentana() {
		return true;
	}

	@Override
	protected VentanaDeMenu ventana(String frase) {
		VentanaDeMenu w = new VentanaDeMenu(this.jugador, "muebles", FIGURA, TITULO)
			.dato("temas", String.join("/", this.estantes.stream().map(Estante::nombre).toList())).dato("iconos", String.join("/", this.estantes.stream().map(Estante::icono).toList())).dato("tema", this.estantes.indexOf(this.donde))
			.dato("lista", this.donde == null ? "«" + this.busca + "»" : this.donde.nombre).dato("cuantos", this.lista.stream().mapToInt(m -> m.suyos().size()).sum()).dato("busca", this.busca)
			.hace("tema", VentanaDeMenu.cada(this.estantes.size(), k -> {
				this.ver(this.estantes.get(k));
				this.contestar("");
			}))
			.escribe("buscar", que -> {
				if (Ordenes.llana(que.strip()).isEmpty()) {
					this.ver(this.estantes.getFirst());
				} else {
					this.hallar(que);
				}
				this.contestar("");
			});
		if (this.donde != null && this.donde.foto != null) {
			w.dato("foto", this.donde.foto).dato("ayuda", this.donde.ayuda);
		}
		if (!frase.isEmpty()) {
			w.dato("dice", frase);
		}
		for (int k = 0; k < this.lista.size(); k++) {
			CatalogoRecetas.Modelo m = this.lista.get(k);
			boolean varios = m.suyos().size() > 1;
			w.cosa("l" + k, varios ? m.nombre() : m.muestra().nombre(), null, m.muestra().icono(), VentanaDeMenu.marcas("sec", "l", "varios", varios ? m.suyos().size() : null, "este", m == this.modelo ? 1 : null), List.of(() -> this.elegir(m, m.muestra())));
		}
		Recetas.Objeto o = this.elegido;
		if (o == null) {
			return w;
		}
		int monton = monton(o), lleva = this.jugador.getInventory().countItem(o.icono().getItem());
		w.dato("objeto", o.nombre()).dato("de", this.de(o)).dato("monton", monton).dato("lleva", lleva).hace("coger", () -> this.coger(o, 1), () -> this.coger(o, monton));
		if (this.modelo.suyos().size() > 1) {
			w.dato("cuales", this.modelo.cuantos());
			for (int k = 0; k < this.modelo.suyos().size(); k++) {
				Recetas.Objeto suyo = this.modelo.suyos().get(k);
				w.cosa("v" + k, suyo.nombre(), null, suyo.icono(), VentanaDeMenu.marcas("sec", "v", "este", suyo == o ? 1 : null), List.of(() -> this.elegir(this.modelo, suyo)));
			}
		}
		return w;
	}

	// --- En Bedrock --------------------------------------------------------------------------------------

	/** Las fotos son las de Java: las copia herramientas/ventanas_bedrock.py. */
	private static String foto(String cual) {
		return "ui/calvos/mueble/" + cual.replace("mueble_", "");
	}

	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		String dice = frase.isEmpty() ? this.saludo() : frase;
		if (this.donde == null && this.busca.isEmpty()) {
			Aspecto a = Aspecto.taquilla(this.jugador, FIGURA, TITULO, dice).entrada(
				"Gratis en tu parcela", null, foto("casa"), List.of(Texto.de("&7Elige un apartado y coge lo que quieras, sin pagar nada.")),
				List.of(new Aspecto.Toque(Aspecto.Papel.ORO, "Buscar", () -> this.irse(MenuMuebles::preguntar)))
			);
			for (Estante e : this.estantes) {
				a.directo(e.foto != null ? foto(e.foto) + "_m" : Formularios.imagen(this.jugador, e.suyos.getFirst().icono()), e.nombre, () -> {
					this.ver(e);
					this.contestar("");
				});
			}
			return a;
		}
		Aspecto a = Aspecto.taquilla(this.jugador, FIGURA, this.colores ? this.modelo.nombre() : this.donde == null ? "«" + this.busca + "»" : this.donde.nombre, dice);
		List<CatalogoRecetas.Modelo> l = this.colores ? CatalogoRecetas.variantes(this.modelo) : this.lista;
		int paginas = Math.max(1, Math.ceilDiv(l.size(), POR_HOJA));
		for (CatalogoRecetas.Modelo m : l.subList(this.pagina * POR_HOJA, Math.min(l.size(), (this.pagina + 1) * POR_HOJA))) {
			Recetas.Objeto o = m.muestra();
			boolean varios = m.suyos().size() > 1;
			List<Aspecto.Toque> toques = new ArrayList<>(List.of(new Aspecto.Toque(Aspecto.Papel.ORO, "Coger uno", () -> this.deEsta(m, o, 1))));
			if (monton(o) > 1) {
				toques.add(new Aspecto.Toque(Aspecto.Papel.AZUL, "Coger " + monton(o), () -> this.deEsta(m, o, monton(o))));
			}
			if (varios) {
				toques.add(new Aspecto.Toque(Aspecto.Papel.AZUL, "Ver " + m.cuantos(), () -> {
					this.modelo = m;
					this.elegido = o;
					this.colores = true;
					this.contestar("");
				}));
			}
			int lleva = this.jugador.getInventory().countItem(o.icono().getItem());
			List<Component> que = new ArrayList<>(List.of(Texto.de(varios ? "&7En " + m.cuantos() + "." : this.donde != null && this.donde.nuestro ? "&7Copia de adorno para tu parcela." : "&7" + this.de(o) + ".")));
			if (lleva > 0) {
				que.add(Texto.de("&aLlevas " + lleva + "."));
			}
			a.articulo('i', "", varios || this.colores ? m.nombre() : o.nombre(), Formularios.imagen(this.jugador, o.icono()), que, toques, o == this.elegido);
		}
		if (paginas > 1) {
			a.directo("items/book_normal", "Página " + ((this.pagina + 1) % paginas + 1) + " de " + paginas, () -> {
				this.pagina = (this.pagina + 1) % paginas;
				this.contestar("");
			});
		}
		return a.sinNada("No hay ningún mueble con ese nombre", "ui/calvos/icono_buscar");
	}

	private void deEsta(CatalogoRecetas.Modelo m, Recetas.Objeto o, int cuantos) {
		if (!this.colores) {
			this.modelo = m;
		}
		this.elegido = o;
		this.coger(o, cuantos);
	}

	/** En Bedrock no se escribe dentro de una vitrina: se pregunta aparte. */
	private static void preguntar(ServerPlayer j) {
		Ventanas.abrir(
			j, BUSCAR, true, DialogAction.CLOSE, List.of(Ventanas.texto("&fEscribe el nombre de un mueble.")), List.of(Ventanas.campo("nombre", "Nombre del mueble", 40)),
			List.of(Ventanas.principal(Ventanas.boton("spyglass", "&lBuscar", null, 220, Ventanas.plantilla("muebles $(nombre)")))), Ventanas.boton("Cerrar", null, 100, null), 1
		);
	}

	@Override
	protected Runnable atras() {
		if (this.propia || this.donde == null && !this.colores) {
			return null;
		}
		return () -> {
			if (this.colores) {
				this.colores = false;
			} else {
				this.donde = null;
			}
			this.contestar("");
		};
	}

	// --- Lo demás ----------------------------------------------------------------------------------------

	@Override
	protected String saludo() {
		if (this.propia) {
			return "";
		}
		return this.colores ? "Hay " + this.modelo.cuantos() + "." : this.donde == null && this.busca.isEmpty() ? "Gratis en el modo creativo." : this.lista.isEmpty() ? "Prueba con una palabra más corta." : "Elige un mueble.";
	}

	@Override
	protected void rellenar() {
	}

	@Override
	protected Component titulo(String frase) {
		return Texto.de("&0&l" + TITULO);
	}
}
