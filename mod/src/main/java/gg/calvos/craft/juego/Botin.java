package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * Los objetos del asalto del Rey Creeper, aparte de las monedas: unos seguros, otro al azar y, de vez en cuando, una de las cuatro piezas que solo salen ahí.
 * Las piezas son de quien las gana: el arma se recupera como las demás (ver {@link Armas}), los complementos no son objetos (ver {@link Feria}) y el trono se guarda solo (ver {@link Miniaturas}).
 */
final class Botin {
	/** Cómo se consiguen las piezas: se lee en sus fichas. */
	static final String COMO = "Botín del asalto del Rey Creeper, los sábados a las 22:00.";
	/** Una de cada tres victorias, y a la tercera seguida sin pieza, seguro. */
	static final int CADA = 3;

	enum Pieza {
		PETARDAZO("petardazo", "El Petardazo", "una maza: cada cuarto golpe estalla sin romper bloques"), MANTO("manto", "Manto real", "un complemento para la espalda"),
		MECHITA("mechita", "Mechita", "una creeper pequeña que se sienta en tu hombro"), TRONO("trono", "Trono del rey", "un mueble para tu parcela en el que te puedes sentar");

		/** La misma que en Armas o en Feria, y la que se guarda en la cuenta: no cambiarla. */
		final String clave;
		final String nombre, que;

		Pieza(String clave, String nombre, String que) {
			this.clave = clave;
			this.nombre = nombre;
			this.que = que;
		}
	}

	private Botin() {
	}

	static boolean es(String clave) {
		return List.of(Pieza.values()).stream().anyMatch(p -> p.clave.equals(clave));
	}

	static boolean tiene(UUID id, Pieza p) {
		return Parcelas.cuenta(id).botin.contains(p.clave);
	}

	/** Lo de esta semana. Se llama dentro de la partida, así que los objetos van al baúl, y dónde están lo cuenta {@link Baul#tick}. */
	static void dar(ServerPlayer j, boolean gana) {
		List<String> lineas = new ArrayList<>(List.of(dar(j, Items.DIAMOND, gana ? 4 : 2, "diamantes"), dar(j, Items.EXPERIENCE_BOTTLE, gana ? 16 : 8, "botellas de experiencia")));
		if (gana) {
			lineas.add(dar(j, Items.GOLDEN_APPLE, 2, "manzanas doradas"));
			lineas.add(alAzar(j));
		}
		List<Pieza> faltan = List.of(Pieza.values()).stream().filter(p -> !tiene(j.getUUID(), p)).toList();
		if (gana && faltan.isEmpty()) {
			lineas.add(alAzar(j));
		}
		String ultima = lineas.removeLast();
		j.sendSystemMessage(Texto.aviso("&fTu botín: " + String.join("&f, ", lineas) + " &fy " + ultima + "&f."));
		if (gana && !faltan.isEmpty()) {
			pieza(j, faltan);
		}
	}

	private static String dar(ServerPlayer j, net.minecraft.world.item.Item que, int cuantos, String nombre) {
		Baul.entregar(j, new ItemStack(que, cuantos));
		return "&e" + cuantos + " " + nombre;
	}

	private static String alAzar(ServerPlayer j) {
		ItemStack i;
		String nombre;
		switch (j.getRandom().nextInt(4)) {
			case 0 -> {
				i = new ItemStack(Items.TOTEM_OF_UNDYING);
				nombre = "un tótem de la inmortalidad";
			}
			case 1 -> {
				i = new ItemStack(Items.NETHERITE_INGOT);
				nombre = "un lingote de netherita";
			}
			case 2 -> {
				i = EnchantmentHelper.createBook(new EnchantmentInstance(j.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING), 1));
				nombre = "un libro de Reparación";
			}
			default -> {
				i = new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);
				nombre = "una manzana dorada encantada";
			}
		}
		Baul.entregar(j, i);
		return "&d" + nombre;
	}

	private static void pieza(ServerPlayer j, List<Pieza> faltan) {
		UUID id = j.getUUID();
		int van = Parcelas.cuenta(id).sinPieza + 1;
		if (van < CADA && j.getRandom().nextInt(CADA) != 0) {
			Parcelas.cambiar(id, c -> c.sinPieza = van);
			int quedan = CADA - van;
			j.sendSystemMessage(Texto.aviso("&fEsta vez no hay pieza exclusiva. La tendrás, como muy tarde, " + (quedan == 1 ? "en tu &epróxima victoria" : "dentro de &e" + quedan + " victorias") + "&f."));
			return;
		}
		Pieza p = faltan.get(j.getRandom().nextInt(faltan.size()));
		conseguir(j, p);
		Juegos.sonar(j, SoundEvents.TOTEM_USE, 0.5F, 1.2F);
		var linea = Texto.aviso("&6&l¡Pieza exclusiva! &e" + p.nombre + "&f, " + p.que + ". " + (p == Pieza.PETARDAZO ? "Solo tú puedes llevarla." : p == Pieza.TRONO ? "Está en «Mi colección». " : p == Pieza.MECHITA ? "Ya va contigo. " : "Ya lo llevas puesto. "));
		j.sendSystemMessage(switch (p) {
			case PETARDAZO -> linea;
			case TRONO -> linea.append(Texto.boton("&a[Ver el trono]", Bedrock.es(j) ? "/perfil coleccion" : "/perfil trofeos", "&fAbre «Mi colección»"));
			default -> linea.append(Texto.boton("&a[Cambiarlo]", "/taller objeto " + p.clave, "&7Complementos para la espalda"));
		});
	}

	static void conseguir(ServerPlayer j, Pieza p) {
		Parcelas.cambiar(j.getUUID(), c -> {
			c.sinPieza = 0;
			c.botin.add(p.clave);
			if (Feria.de(p.clave) != null) {
				c.feria.add(p.clave);
				c.espalda = p.clave;
			}
		});
		if (p == Pieza.PETARDAZO) {
			Armas.conseguir(j, Armas.de(p.clave));
		}
	}
}
