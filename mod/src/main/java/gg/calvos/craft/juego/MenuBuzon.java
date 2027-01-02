package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import gg.calvos.craft.PaqueteRecursos;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

/** Lo que le han enviado a cada uno: un clic lo pasa a su inventario. El dibujo sale de herramientas/generar_menu_paquetes.py. */
final class MenuBuzon extends Compras {
	static final Lamina LAMINA = new Lamina("menu_paquetes.json", "paquetes");
	private static final int COLUMNAS = 6;
	/** El centro del panel de la derecha. */
	private static final double PANEL = 145;

	private MenuBuzon(int id, Inventory inventario, ServerPlayer j) {
		super(id, inventario, j);
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		mostrar(j, new MenuBuzon(0, j.getInventory(), j).saludo(), (id, inventario) -> new MenuBuzon(id, inventario, j));
	}

	@Override
	protected boolean enVentana() {
		return true;
	}

	/** Con el modpack, la caja abierta y el inventario a la vista (cliente/BuzonPropio.java). */
	@Override
	protected VentanaDeMenu ventana(String frase) {
		List<Paqueteria.Hueco> l = this.lleno().stream().limit(Paqueteria.BUZON).toList();
		VentanaDeMenu v = new VentanaDeMenu(this.jugador, "buzon", Paqueteria.FIGURA, "Mi buzón").dato("caben", Paqueteria.BUZON).dato(frase.equals(this.saludo()) ? "saluda" : "dice", frase)
			.hace("todo", () -> this.recoger(this.lleno())).hace("enviar", () -> this.irse(q -> Paqueteria.destinatario(q, "", null)));
		l.stream().map(h -> h.paquete().de).distinct().forEach(id -> v.cosa(id.toString(), Parcelas.nombre(id), null, SeBusca.cabeza(id), "", List.of()));
		for (Paqueteria.Hueco h : l) {
			// El mismo objeto conserva su clave aunque se recojan otros: por ella se sabe cuál se ha ido.
			v.cosa(h.paquete().numero + "-" + h.paquete().objetos.indexOf(h.objeto()), Toldo.nombre(this.jugador, h.objeto().ver()), null, h.objeto().ver(), VentanaDeMenu.marcas(
				"de", h.paquete().de, "numero", h.paquete().numero, "hace", Administradores.hace(h.paquete().enviado)
			), List.of(() -> this.recoger(List.of(h))));
		}
		return v;
	}

	/** En Bedrock, con el mismo reparto que una tienda: se recoge lo que se toca. */
	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		List<Paqueteria.Hueco> lleno = this.lleno();
		String figura = "ui/calvos/boton/paquetes";
		Runnable enviar = () -> this.irse(q -> Paqueteria.destinatario(q, "", null));
		Aspecto l = Aspecto.taquilla(this.jugador, Paqueteria.FIGURA, "Mi buzón", frase).sinNada("No tienes paquetes por recoger", figura);
		if (lleno.isEmpty()) {
			return l.entrada("Buzón vacío", figura, List.of(linea("&7Aquí aparecen los paquetes que te envían otros jugadores.")), List.of(new Aspecto.Toque(Aspecto.Papel.ORO, "Enviar un paquete", enviar)));
		}
		l.entrada(lleno.size() + " de " + Paqueteria.BUZON + " huecos", figura, lleno.stream().map(Paqueteria.Hueco::paquete).distinct().limit(5).map(p -> {
			long son = lleno.stream().filter(h -> h.paquete() == p).count();
			return linea("&f" + Parcelas.nombre(p.de) + "&7: " + (son == 1 ? "1 objeto" : son + " objetos") + ", " + Administradores.hace(p.enviado));
		}).toList(), List.of(new Aspecto.Toque(Aspecto.Papel.ORO, "Recoger todo", () -> this.recoger(lleno)), new Aspecto.Toque(Aspecto.Papel.AZUL, "Enviar un paquete", enviar)));
		lleno.stream().limit(Paqueteria.BUZON).forEach(h -> l.objeto(h.objeto().ver(), () -> this.recoger(List.of(h))));
		return l;
	}

	/** Lo que se recoge va a parar a él. */
	@Override
	protected boolean inventario() {
		return true;
	}

	private List<Paqueteria.Hueco> lleno() {
		return Paqueteria.buzon(this.jugador.getUUID());
	}

	@Override
	protected String saludo() {
		return this.lleno().isEmpty() ? "No tienes paquetes por recoger." : this.tactil ? "Toca un objeto para recogerlo." : "Haz clic en un objeto para recogerlo.";
	}

	private Orden orden() {
		List<Paqueteria.Hueco> l = this.lleno();
		if (l.isEmpty() && this.tactil) {
			return new Orden("aceptar", "Enviar un paquete", Items.CHEST, () -> this.irse(q -> Paqueteria.destinatario(q, "", null)));
		}
		return l.isEmpty() ? this.nada("Buzón vacío") : new Orden("aceptar", "Recoger todo", Items.HOPPER, () -> this.recoger(l));
	}

	private void recoger(List<Paqueteria.Hueco> cuales) {
		// Con el menú abierto ha podido empezar a construir.
		if (Obra.activa(this.jugador) || !Proteccion.ciudad(this.jugador)) {
			this.cerrar();
			return;
		}
		this.contestar(Paqueteria.recoger(this.jugador, cuales));
	}

	@Override
	protected void rellenar() {
		List<Paqueteria.Hueco> l = this.lleno();
		for (int i = 0; i < Math.min(Paqueteria.BUZON, l.size()); i++) {
			Paqueteria.Hueco h = l.get(i);
			this.muestra(9 * (1 + i / COLUMNAS) + i % COLUMNAS, h.objeto().ver(), List.of(
				"&fDe &e" + Parcelas.nombre(h.paquete().de), "&7Paquete " + h.paquete().numero + " · " + Administradores.hace(h.paquete().enviado)
			), x -> this.recoger(List.of(h)));
		}
		if (!this.dibujado || this.tactil) {
			this.getContainer().setItem(4, icono(Items.CHEST, "&fTu buzón: &e" + l.size() + " de " + Paqueteria.BUZON));
		}
		this.abajo(this::orden);
	}

	@Override
	protected int tono() {
		return Titulos.color(Paqueteria.FIGURA);
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&lMi buzón");
		}
		int hay = this.lleno().size();
		JsonArray barra = LAMINA.datos.getAsJsonArray("barra");
		return MenuMisiones.cabecera(this.jugador, Paqueteria.FIGURA, "Mi buzón", frase)
			.append(LAMINA.pieza(LAMINA.datos.get("buzon").getAsString())).append(LAMINA.pieza(barra.get(Math.min(hay, barra.size() - 1)).getAsString()))
			.append(LAMINA.centrar("paquetes_cuenta", 10, PANEL, hay + " de " + Paqueteria.BUZON, CLARO))
			.append(MenuMisiones.inventario()).append(this.pie(this.orden()));
	}
}
