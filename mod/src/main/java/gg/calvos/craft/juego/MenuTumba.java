package gg.calvos.craft.juego;

import eu.pb4.graves.grave.Grave;
import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que hay en una tumba. De lejos, con la brújula, solo se mira; junto a ella se recoge.
 * Qué se guarda y quién puede abrirla lo sigue decidiendo Universal Graves.
 */
public final class MenuTumba extends Botonera {
	private static final Lamina LAMINA = new Lamina("menu_tumba.json", "tumba");
	private static final int CLARO = 0xF4F7FF, SUAVE = 0xC3CFEA, SALUDO = 0xD5E3FA;
	private static final int PRIMERO = 9, POR_PAGINA = 36, PIE = 45;
	/** Desde aquí se toca una tumba. */
	private static final double ALCANCE = 6;

	/** Lo que no se puede deshacer se pregunta antes. */
	private enum Pregunta {
		ABRIR, SOLTAR
	}

	private final Grave tumba;
	private final boolean cerca;
	private int pagina;
	private Pregunta pregunta;
	private String puesta = "";
	private int cuantos;

	private MenuTumba(int id, Inventory inventario, ServerPlayer j, Grave tumba, boolean cerca) {
		super(id, inventario, j);
		this.tumba = tumba;
		this.cerca = cerca;
		this.colocar();
	}

	/** @return falso si ha de salir el menú del mod: el de quien administra tumbas a distancia */
	public static boolean abrir(ServerPlayer j, Grave tumba, boolean modificar, boolean traer) {
		boolean junto = junto(j, tumba);
		if (traer || modificar && !junto) {
			return false;
		}
		mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new MenuTumba(id, inventario, j, tumba, junto && tumba.canTakeFrom(j)), Component.empty()), estado(j, tumba));
		return true;
	}

	private static GlobalPos sitio(Grave tumba) {
		return tumba.getLocation().asGlobalPos();
	}

	private static boolean junto(ServerPlayer j, Grave tumba) {
		GlobalPos s = sitio(tumba);
		return j.level().dimension() == s.dimension() && j.position().distanceTo(Vec3.atCenterOf(s.pos())) < ALCANCE;
	}

	/** Lo que está puesto ahora se puede hacer todavía. */
	private boolean puede() {
		return this.cerca && !this.tumba.isRemoved() && junto(this.jugador, this.tumba) && this.tumba.canTakeFrom(this.jugador);
	}

	private static String estado(ServerPlayer j, Grave tumba) {
		if (!tumba.isProtected()) {
			return "Cualquiera puede abrirla";
		}
		if (!tumba.isTimeProtected()) {
			return "Protegida";
		}
		long quedan = tumba.getTimeLeft(eu.pb4.graves.grave.GraveManager.INSTANCE.getProtectionTime(), eu.pb4.graves.config.ConfigManager.getConfig().protection.useRealTime);
		return quedan < 60 ? "Protegida menos de 1 min más" : "Protegida " + quedan / 60 + " min más";
	}

	/** A qué distancia está, o en qué mundo. */
	private static String donde(ServerPlayer j, Grave tumba) {
		GlobalPos s = sitio(tumba);
		if (j.level().dimension() == s.dimension()) {
			return "A " + Math.round(j.position().distanceTo(Vec3.atCenterOf(s.pos()))) + " m";
		}
		return s.dimension() == Level.NETHER ? "En el Nether" : s.dimension() == Level.END ? "En el End" : s.dimension() == Level.OVERWORLD ? "En el mundo normal" : "En otro mundo";
	}

	private static String coordenadas(Grave tumba) {
		var p = sitio(tumba).pos();
		return p.getX() + ", " + p.getY() + ", " + p.getZ();
	}

	private String nombre() {
		return this.tumba.isOwner(this.jugador) ? "Tu tumba" : "Tumba de " + this.tumba.getProfile().name();
	}

	/** Los que tienen algo, por su número dentro de la tumba. */
	private List<Integer> llenos() {
		Container c = this.tumba.asInventory();
		List<Integer> l = new ArrayList<>();
		for (int n = 0; n < c.getContainerSize(); n++) {
			if (!c.getItem(n).isEmpty()) {
				l.add(n);
			}
		}
		return l;
	}

	private int paginas() {
		return Math.max(1, (this.cuantos + POR_PAGINA - 1) / POR_PAGINA);
	}

	/** Dejarla abierta a todos solo lo decide su dueño. */
	private boolean ofrece(Pregunta p) {
		return this.cerca && (p == Pregunta.ABRIR ? this.tumba.isProtected() && this.tumba.isOwner(this.jugador) : !this.tumba.isProtected());
	}

	private boolean viaja() {
		return !this.cerca && this.tumba.isOwner(this.jugador) && Viajes.puedeTumba(this.jugador, sitio(this.tumba));
	}

	@Override
	protected void rellenar() {
		List<Integer> llenos = this.llenos();
		this.cuantos = llenos.size();
		this.pagina = Math.min(this.pagina, this.paginas() - 1);
		if (this.pregunta != null) {
			this.preguntar();
			return;
		}
		Container dentro = this.tumba.asInventory();
		if (this.tactil && !this.cerca) {
			// Aquí nada se toca: en una lista es más claro un párrafo que un botón por objeto.
			ItemStack lista = icono(Items.CHEST, llenos.isEmpty() ? "&eNo hay ningún objeto" : "&eDentro hay");
			lista.set(DataComponents.LORE, new ItemLore(llenos.stream().map(dentro::getItem).<Component>map(i -> Texto.de("&f").append(i.getHoverName()).append(i.getCount() > 1 ? " ×" + i.getCount() : "")).toList()));
			this.getContainer().setItem(PRIMERO, lista);
		} else {
			for (int i = 0; i < POR_PAGINA && this.pagina * POR_PAGINA + i < llenos.size(); i++) {
				int n = llenos.get(this.pagina * POR_PAGINA + i);
				this.getContainer().setItem(PRIMERO + i, dentro.getItem(n).copy());
				if (this.cerca) {
					this.acciones.put(PRIMERO + i, x -> this.recoger(n));
				}
			}
		}
		if (this.paginas() > 1 && !(this.tactil && !this.cerca)) {
			this.boton(7, 1, 1, icono(Items.ARROW, "&fAnterior"), x -> this.pasar(-1), 134, 18.4, 17, 11);
			this.boton(8, 1, 1, icono(Items.ARROW, "&fSiguiente"), x -> this.pasar(1), 153, 18.4, 17, 11);
		}
		if (this.cerca) {
			Pregunta otra = this.ofrece(Pregunta.ABRIR) ? Pregunta.ABRIR : this.ofrece(Pregunta.SOLTAR) ? Pregunta.SOLTAR : null;
			ItemStack todo = icono(Items.CHEST, "&fRecogerlo todo", "&7Cada cosa vuelve a su sitio" + (this.tumba.getXp() > 0 ? ", con tu experiencia" : ""));
			if (otra == null) {
				this.boton(PIE, 9, 1, todo, x -> this.recogerTodo(), 5, 109, 166, 14.6);
				return;
			}
			this.boton(PIE, 5, 1, todo, x -> this.recogerTodo(), 5, 109, 91, 14.6);
			ItemStack i = otra == Pregunta.ABRIR ? icono(Items.IRON_DOOR, "&fDejar que otros la abran", "&7Cualquiera podrá llevarse lo que hay dentro") : icono(Items.HOPPER, "&fSoltarlo todo al suelo", "&7La tumba se rompe y los objetos caen a su lado");
			this.boton(PIE + 5, 4, 1, i, x -> this.cambiar(otra), 98.6, 109, 72.4, 14.6);
			return;
		}
		boolean viaja = this.viaja();
		this.nota(PIE, viaja ? 6 : 9, icono(Items.RECOVERY_COMPASS, "&f" + donde(this.jugador, this.tumba) + " &7(" + coordenadas(this.tumba) + ")", "&7La brújula señala hacia ella", "&7Acércate y tócala para recoger tus cosas"));
		if (viaja) {
			this.boton(PIE + 6, 3, 1, icono(Items.ENDER_PEARL, "&fViajar cerca", "&7Un viaje por cada muerte", "&7Llegarás a unos pasos de la tumba"), x -> this.irse(Viajes::tumba), 115.4, 109, 55.6, 14.6);
		}
	}

	private void preguntar() {
		boolean abrir = this.pregunta == Pregunta.ABRIR;
		if (!this.dibujado) {
			this.getContainer().setItem(22, abrir
				? icono(Items.IRON_DOOR, "&f¿Dejar que otros la abran?", "&7Cualquier jugador podrá abrir tu tumba", "&7y llevarse lo que hay dentro.", "&cNo se puede deshacer.")
				: icono(Items.HOPPER, "&f¿Soltarlo todo al suelo?", "&7La tumba se rompe y los objetos caen a su lado.", "&7Cualquiera podrá recogerlos", "&7y desaparecen a los 5 minutos."));
		}
		this.boton(PIE, 4, 1, icono(Items.BARRIER, abrir ? "&cSí, dejar que la abran" : "&cSí, soltarlo todo"), x -> this.confirmar(), 5, 109, 73.4, 14.6);
		this.boton(PIE + 4, 5, 1, icono(Items.SHIELD, abrir ? "&fNo, mantenerla protegida" : "&fNo, dejarlo dentro"), x -> this.cambiar(null), 81.4, 109, 89.6, 14.6);
	}

	@Override
	protected int primero() {
		return this.pregunta != null ? PIE + 6 : this.cerca ? this.ofrece(Pregunta.ABRIR) || this.ofrece(Pregunta.SOLTAR) ? PIE + 2 : PIE + 4 : -1;
	}

	private void pasar(int paso) {
		this.pagina = Math.floorMod(this.pagina + paso, this.paginas());
		this.refrescar();
	}

	private void cambiar(Pregunta p) {
		this.pregunta = p;
		this.refrescar();
	}

	private void refrescar() {
		this.contestar(estado(this.jugador, this.tumba));
	}

	private void confirmar() {
		Pregunta p = this.pregunta;
		this.pregunta = null;
		if (!this.puede()) {
			this.cerrar();
		} else if (!this.ofrece(p)) {
			this.refrescar();
		} else if (p == Pregunta.ABRIR) {
			this.tumba.disableProtection();
			this.refrescar();
		} else {
			this.cerrar();
			this.tumba.destroyGrave(CalvosCraft.servidor(), this.jugador);
		}
	}

	/** Un objeto, al inventario; lo que no quepa se queda. */
	private void recoger(int n) {
		Container dentro = this.tumba.asInventory();
		if (!this.puede() || n >= dentro.getContainerSize()) {
			this.cerrar();
			return;
		}
		ItemStack i = dentro.getItem(n);
		int antes = i.getCount();
		this.jugador.getInventory().add(i);
		dentro.setChanged();
		this.trasRecoger(i.getCount() < antes, false);
	}

	private void recogerTodo() {
		if (!this.puede()) {
			this.cerrar();
			return;
		}
		int antes = this.llenos().size();
		this.tumba.quickEquip(this.jugador);
		this.trasRecoger(this.tumba.isRemoved() || this.llenos().size() < antes, true);
	}

	private void trasRecoger(boolean algo, boolean todo) {
		// Vacía, desaparece y suelta la experiencia.
		if (this.tumba.isRemoved() || this.tumba.tryBreak(CalvosCraft.servidor(), this.jugador)) {
			this.cerrar();
			return;
		}
		this.tumba.updateDisplay();
		int quedan = this.llenos().size();
		String resto = quedan == 1 ? "ueda 1 objeto" : "uedan " + quedan + " objetos";
		this.contestar(!algo ? "No te cabe nada más" : todo ? "No te cabe todo: q" + resto : "Q" + resto + " dentro");
	}

	/** Cambia sola al pasar el tiempo o si otro se lleva algo. */
	@Override
	public void broadcastChanges() {
		if (this.jugador.containerMenu == this && this.jugador.tickCount % 10 == 0) {
			if (this.tumba.isRemoved() || this.cerca && !this.tumba.canTakeFrom(this.jugador)) {
				this.jugador.closeContainer();
				return;
			}
			if (this.pregunta == null && (!this.puesta.equals(this.firma()) || this.llenos().size() != this.cuantos)) {
				this.refrescar();
				return;
			}
		}
		super.broadcastChanges();
	}

	/** Lo que hace que haya que volver a dibujarlo. */
	private String firma() {
		return estado(this.jugador, this.tumba) + this.viaja();
	}

	@Override
	protected Component titulo(String frase) {
		this.puesta = this.firma();
		if (!this.dibujado) {
			return this.tactil ? Texto.de(this.nombre()) : Texto.de("&0" + this.nombre() + (this.pregunta == null ? " &8· " + estado(this.jugador, this.tumba) : ""));
		}
		String nombre = this.nombre();
		boolean largo = LAMINA.ancho(nombre, 12) > 134;
		MutableComponent t = Component.empty().append(LAMINA.pieza(arte("fondo"))).append(Titulos.figura("tumba"))
			.append(LAMINA.escribir(largo ? "tumba_nombre_largo" : "tumba_nombre", largo ? 8.6 : 12, Titulos.TEXTO, nombre, CLARO))
			.append(LAMINA.escribir("tumba_frase", 7.2, Titulos.TEXTO, frase, SALUDO));
		if (this.pregunta != null) {
			return t.append(LAMINA.pieza(arte(this.pregunta == Pregunta.ABRIR ? "pregunta_abrir" : "pregunta_soltar")));
		}
		t.append(LAMINA.pieza(arte("huecos")));
		if (this.paginas() > 1) {
			t.append(LAMINA.pieza(arte("flechas")));
		}
		if (this.cerca) {
			return t.append(LAMINA.pieza(arte(this.ofrece(Pregunta.ABRIR) ? "recoger_abrir" : this.ofrece(Pregunta.SOLTAR) ? "recoger_soltar" : "recoger")));
		}
		boolean viaja = this.viaja();
		String guia = donde(this.jugador, this.tumba) + " · " + (viaja ? coordenadas(this.tumba) : "sigue la brújula hasta " + coordenadas(this.tumba));
		return t.append(LAMINA.pieza(arte(viaja ? "viajar" : "lejos"))).append(LAMINA.centrar("tumba_pie", 6.8, viaja ? 58.7 : 88, guia, SUAVE));
	}

	private static String arte(String clave) {
		return LAMINA.datos.get(clave).getAsString();
	}

	@Override
	protected void decir(String frase) {
		if (!frase.isEmpty() && !frase.equals(estado(this.jugador, this.tumba))) {
			this.jugador.sendSystemMessage(Texto.aviso("&f" + frase + "."));
		}
	}

	/** Junto a ella se puede hacer sitio en el inventario sin cerrar. */
	@Override
	protected boolean libre(int hueco, ContainerInput tipo) {
		return this.cerca && (hueco >= HUECOS && (tipo == ContainerInput.PICKUP || tipo == ContainerInput.SWAP || tipo == ContainerInput.THROW) || hueco == -999 && tipo == ContainerInput.PICKUP);
	}

	@Override
	public boolean stillValid(Player quien) {
		return super.stillValid(quien) && !this.tumba.isRemoved() && (!this.cerca || junto(this.jugador, this.tumba));
	}
}
