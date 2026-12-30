package gg.calvos.craft.juego;

import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Lo que comparten «Mis monedas» y «Mi colección»: el botón grande de abajo, con su precio y su segundo clic, y el de volver. */
abstract class Compras extends Botonera {
	protected static final int CLARO = 0xFFFFFF, SUAVE = 0xA5B4D4, VERDE = 0x7FE09A, ORO = 0xFFD66E;
	private static final int TINTA = 0x3E2608;
	/** A partir de aquí, un segundo clic para confirmarlo. */
	private static final int CARO = 200;
	private static final Lamina COMUN = MenuMisiones.LAMINA;
	/** Pide el color apagado: no hace nada, o quita algo. */
	private static final String APAGADO = "dejar";

	/** Lo que hace el botón de abajo a la derecha. @param dibujo su color: aceptar, entregar o dejar */
	protected record Orden(String dibujo, String texto, Item icono, Runnable accion) {
	}

	/** Ya ha hecho un clic en comprar. */
	protected boolean seguro;

	Compras(int id, Inventory inventario, ServerPlayer j) {
		super(id, inventario, j);
	}

	/** Lo que se lee arriba mientras no se haga nada. */
	protected abstract String saludo();

	protected final int saldo() {
		return Parcelas.cuenta(this.jugador.getUUID()).monedas;
	}

	protected final void sonar(boolean bien) {
		this.jugador.level().playSound(null, this.jugador.blockPosition(), bien ? SoundEvents.PLAYER_LEVELUP : SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.6F, bien ? 1.3F : 1);
	}

	/** Comprueba el saldo y pide el segundo clic si es caro. */
	protected final Orden compra(String texto, int precio, String pregunta, Runnable hacer) {
		int falta = precio - this.saldo();
		if (falta > 0) {
			return new Orden(APAGADO, "Te faltan " + falta, Items.BARRIER, () -> {
				this.sonar(false);
				this.contestar("Te faltan " + falta + " monedas.");
			});
		}
		if (precio < CARO || this.seguro) {
			return new Orden(this.seguro ? "entregar" : "aceptar", this.seguro ? "Confirmar" : texto, Items.EMERALD, () -> {
				this.seguro = false;
				hacer.run();
			});
		}
		return new Orden("aceptar", texto, Items.GOLD_INGOT, () -> {
			this.seguro = true;
			this.contestar(pregunta);
		});
	}

	/** Solo informa. */
	protected final Orden nada(String texto) {
		return new Orden(APAGADO, texto, Items.PAPER, () -> this.contestar(this.saludo()));
	}

	protected final MutableComponent dibujar(Orden o) {
		return COMUN.pieza(COMUN.datos.getAsJsonObject("botones").get(o.dibujo).getAsString()).append(COMUN.centrar("mision_boton", 8, 116.2, o.texto, o.dibujo.equals(APAGADO) ? SUAVE : o.dibujo.equals("seguro") ? CLARO : TINTA));
	}

	protected final void abajo(Consumer<ServerPlayer> volver, Supplier<Orden> orden) {
		this.abajo("Volver", volver, orden);
	}

	/** @param salida lo que dice el botón de la izquierda */
	protected final void abajo(String salida, Consumer<ServerPlayer> volver, Supplier<Orden> orden) {
		this.boton(45, 3, 1, icono(Items.ARROW, "&f" + salida), volver);
		Orden o = orden.get();
		if (this.tactil && o.icono == Items.PAPER) {
			// En una lista, lo que no hace nada se lee arriba: no parece un botón.
			if (!o.texto.isEmpty()) {
				this.getContainer().setItem(51, icono(Items.PAPER, "&e" + o.texto));
			}
			return;
		}
		this.boton(48, 6, 1, icono(this.tactil || o.dibujo.equals(APAGADO) || o.dibujo.equals("seguro") ? o.icono : Items.DYE.pick(DyeColor.LIME), "&f&l" + o.texto), x -> o.accion.run());
	}

	/** En Bedrock, lo de comprar o ponerse va arriba: al elegir algo, la lista vuelve al principio. */
	@Override
	protected int primero() {
		return 51;
	}

	@Override
	protected void decir(String frase) {
		this.jugador.sendSystemMessage(Texto.aviso("&f" + frase));
	}
}
