package gg.calvos.craft.juego;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Cofre personal al que se llega desde cualquier punto de la ciudad, para dejar cosas de supervivencia a salvo: en los cofres de las parcelas podría haber objetos creados.
 * No es el baúl morado de las parcelas, que guarda el inventario mientras se construye (ver Obra y BaulMorado).
 * Va en el archivo del jugador, junto a su inventario: así un apagón no puede duplicar ni perder nada entre los dos.
 */
public final class Baul extends SimpleContainer {
	private static final int HUECOS = 54;

	private record Datos(List<ItemStackWithSlot> objetos, List<ItemStack> pendientes) {
		static final Codec<Datos> CODEC = RecordCodecBuilder.create(i -> i.group(
			tolerante(ItemStackWithSlot.CODEC).fieldOf("objetos").forGetter(Datos::objetos), tolerante(ItemStack.CODEC).fieldOf("pendientes").forGetter(Datos::pendientes)
		).apply(i, Datos::new));
	}

	private static final AttachmentType<Baul> TIPO = AttachmentRegistry.create(
		Identifier.fromNamespaceAndPath(CalvosCraft.ID, "baul"), b -> b.initializer(Baul::new).persistent(Datos.CODEC.xmap(Baul::leer, Baul::escribir)).copyOnDeath()
	);

	/** A quién se le ha dejado algo aquí mientras construía. */
	private static final Set<UUID> PREMIADOS = new HashSet<>();

	/** Lo que no cabe: va entrando según queda sitio. */
	private final List<ItemStack> pendientes = new ArrayList<>();

	private Baul() {
		super(HUECOS);
	}

	public static void registrar() {
		// Con cargar la clase basta, pero antes de que entre nadie.
	}

	/** Como en el inventario normal: si un objeto es de un mod que ya no está, se pierde ese y no el baúl entero. */
	static <A> Codec<List<A>> tolerante(Codec<A> uno) {
		return Codec.of(uno.listOf(), new Decoder<>() {
			@Override
			public <T> DataResult<Pair<List<A>, T>> decode(DynamicOps<T> formato, T datos) {
				return formato.getList(datos).map(cada -> {
					List<A> l = new ArrayList<>();
					cada.accept(x -> uno.parse(formato, x).resultOrPartial(e -> CalvosCraft.LOG.error("Objeto ilegible en un baúl: {}", e)).ifPresent(l::add));
					return Pair.of(l, datos);
				});
			}
		});
	}

	private static Baul leer(Datos d) {
		Baul b = new Baul();
		for (ItemStackWithSlot i : d.objetos) {
			if (i.isValidInContainer(HUECOS)) {
				b.setItem(i.slot(), i.stack());
			}
		}
		b.pendientes.addAll(d.pendientes);
		return b;
	}

	private Datos escribir() {
		return new Datos(
			IntStream.range(0, HUECOS).filter(i -> !this.getItem(i).isEmpty()).mapToObj(i -> new ItemStackWithSlot(i, this.getItem(i))).toList(), List.copyOf(this.pendientes)
		);
	}

	private static Baul de(ServerPlayer j) {
		return j.getAttachedOrCreate(TIPO);
	}

	/** Si ha recibido algo mientras construía, para contárselo una vez al salir. */
	static boolean hayPremios(ServerPlayer j) {
		return PREMIADOS.remove(j.getUUID());
	}

	@Override
	public boolean stillValid(Player j) {
		return Proteccion.ciudad(j) && !Obra.activa(j);
	}

	private void rellenar() {
		while (!this.pendientes.isEmpty()) {
			ItemStack resto = this.addItem(this.pendientes.getFirst());
			if (!resto.isEmpty()) {
				this.pendientes.set(0, resto);
				return;
			}
			this.pendientes.removeFirst();
		}
	}

	static void abrir(ServerPlayer j) {
		if (Obra.impide(j)) {
			return;
		}
		Baul b = de(j);
		b.rellenar();
		int faltan = b.pendientes.size();
		Component titulo = Texto.de(faltan == 0 ? "&0Tu baúl" : "&0Tu baúl &8· Quedan " + faltan + " por entrar");
		j.openMenu(new SimpleMenuProvider((id, inventario, quien) -> ChestMenu.sixRows(id, inventario, b), titulo));
		j.level().playSound(null, j.blockPosition(), SoundEvents.CHEST_OPEN, SoundSource.PLAYERS, 0.5F, 1.1F);
	}

	/** Todo lo que lleva encima, de una vez. */
	static void guardar(ServerPlayer j) {
		if (Obra.impide(j)) {
			return;
		}
		j.closeContainer();
		j.inventoryMenu.removed(j);
		Baul b = de(j);
		Inventory lleva = j.getInventory();
		int fuera = 0;
		for (int i = 0; i < lleva.getContainerSize(); i++) {
			ItemStack resto = lleva.getItem(i);
			if (!resto.isEmpty()) {
				resto = b.addItem(resto);
				lleva.setItem(i, resto);
				fuera += resto.isEmpty() ? 0 : 1;
			}
		}
		if (fuera > 0) {
			j.sendSystemMessage(Texto.aviso("&cTu baúl está lleno. &fNo han cabido &e" + fuera + (fuera == 1 ? " objeto&f." : " objetos&f.")));
			return;
		}
		j.level().playSound(null, j.blockPosition(), SoundEvents.CHEST_CLOSE, SoundSource.PLAYERS, 0.5F, 1.1F);
		j.sendSystemMessage(Texto.de("&aTodo está guardado en tu baúl"), true);
	}

	/** Lo que había en los cofres de una parcela antes de que fuera creativa. */
	static void recibir(ServerPlayer j, List<ItemStack> cosas) {
		Baul b = de(j);
		b.pendientes.addAll(cosas);
		b.rellenar();
	}

	/** Un premio: a la mano o, si está construyendo, al baúl, porque lo que lleva encima en creativo se borra al salir. */
	static void entregar(ServerPlayer j, ItemStack premio) {
		if (Obra.activa(j)) {
			recibir(j, List.of(premio));
			PREMIADOS.add(j.getUUID());
		} else {
			j.getInventory().placeItemBackInInventory(premio, Prediction.SERVER_ONLY);
		}
	}
}
