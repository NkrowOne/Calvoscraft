package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;

/** Lo que puede salir de la Calvomática. Nada da ventaja en las peleas: son adornos, caprichos y ayudas para construir. */
public final class Premios {
	/** Cuanto menos pelo, mejor premio. */
	public enum Rareza {
		PELUSILLA("Pelusilla", "Común", "&f", 0xE6E6E6, 55, 0), MECHON("Mechón", "Raro", "&b", 0x4FC3FF, 29, 1), MELENA("Melena", "Épico", "&d", 0xE46BFF, 13, 3), CALVA("Calva Dorada", "Ultrarraro", "&6", 0xFFC93C, 3, 10);

		/** Cuántos repetidos de su nivel cuesta elegir uno. */
		private static final int CANJE = 5;

		public final String nombre;
		/** Cómo se llama ese nivel en cualquier otro juego. */
		public final String nivel;
		public final String color;
		public final int tinte;
		/** Probabilidad en tanto por ciento. */
		public final int peso;
		/** Vales que da un adorno repetido. */
		public final int vales;

		Rareza(String nombre, String nivel, String color, int tinte, int peso, int vales) {
			this.nombre = nombre;
			this.nivel = nivel;
			this.color = color;
			this.tinte = tinte;
			this.peso = peso;
			this.vales = vales;
		}

		/** Lo que cuesta elegir uno de este nivel, en vales. */
		public int canje() {
			return this.vales * CANJE;
		}
	}

	/** Estela de partículas que rodea la cabeza del jugador. */
	public record Aura(String clave, String nombre, Rareza rareza, ParticleOptions particula) {
	}

	/** Un objeto, un aura, monedas o tiradas gratis; {@code icono} es lo que se enseña al abrir la cápsula. */
	public record Premio(Rareza rareza, String nombre, Supplier<ItemStack> icono, Aura aura, int monedas, int fichas) {
	}

	public static final List<Aura> AURAS = List.of(
		new Aura("musica", "Aura musical", Rareza.MECHON, ParticleTypes.NOTE),
		new Aura("petalos", "Aura de cerezo", Rareza.MECHON, ParticleTypes.CHERRY_LEAVES),
		new Aura("amor", "Aura de amor calvo", Rareza.MELENA, ParticleTypes.HEART),
		new Aura("fuego", "Aura en llamas", Rareza.MELENA, ParticleTypes.SMALL_FLAME),
		new Aura("brillo", "Brillo de calva recién encerada", Rareza.CALVA, ParticleTypes.WAX_OFF)
	);

	private static final List<Premio> TODOS = lista();
	/** Con qué se compara un gorro: con su nombre de serie, que un yunque no cambia. */
	static boolean esGorro(Premio p) {
		return GORROS.contains(p);
	}

	private static final List<Premio> GORROS = TODOS.stream().filter(p -> p.icono.get().get(DataComponents.ITEM_MODEL).getPath().startsWith("gorro_")).toList();

	private Premios() {
	}

	private static Premio objeto(Rareza r, String nombre, Item item, int cuantos, String... lineas) {
		return new Premio(r, nombre, () -> vestir(new ItemStack(item, cuantos), r, nombre, lineas), null, 0, 0);
	}

	private static ItemStack vestir(ItemStack i, Rareza r, String nombre, String... lineas) {
		i.set(DataComponents.ITEM_NAME, Texto.de(r.color + nombre));
		List<Component> l = new java.util.ArrayList<>();
		for (String t : lineas) {
			l.add(Texto.de("&7" + t));
		}
		l.add(Texto.de(r.color + r.nivel + " &7· Calvomática"));
		i.set(DataComponents.LORE, new ItemLore(l));
		return i;
	}

	/** Gorro con modelo propio: se pone en la cabeza con clic derecho y no protege. */
	private static Premio gorro(Rareza r, String clave, String nombre, String frase) {
		return new Premio(r, nombre, () -> {
			ItemStack i = vestir(new ItemStack(Items.PAPER), r, nombre, frase, "Clic derecho para ponértelo");
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "gorro_" + clave));
			i.set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setSwappable(true).build());
			i.set(DataComponents.MAX_STACK_SIZE, 1);
			return i;
		}, null, 0, 0);
	}

	private static List<Premio> lista() {
		List<Premio> l = new java.util.ArrayList<>(List.of(
			objeto(Rareza.PELUSILLA, "Bocadillo de calamares", Items.COOKED_COD, 16, "Se sirve con limón."),
			objeto(Rareza.PELUSILLA, "Champú caducado", Items.EXPERIENCE_BOTTLE, 12, "No se ha echado en falta."),
			objeto(Rareza.PELUSILLA, "Ovillo de pelusas", Items.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE), 32, "Suaves y de origen desconocido."),
			objeto(Rareza.PELUSILLA, "Farolillos de feria", Items.LANTERN, 16, "Iluminan toda una parcela."),
			objeto(Rareza.PELUSILLA, "Cohetes de feria", Items.FIREWORK_ROCKET, 16, "Para las grandes ocasiones."),
			objeto(Rareza.PELUSILLA, "Cristal de escaparate", Items.GLASS, 48, "Ideal para una casa de diseño."),
			new Premio(Rareza.PELUSILLA, "Calderilla: 60 monedas", () -> vestir(new ItemStack(Items.GOLD_NUGGET), Rareza.PELUSILLA, "Calderilla"), null, 60, 0),
			gorro(Rareza.MECHON, "ducha", "Gorro de ducha", "Por si vuelve a crecer."),
			gorro(Rareza.MECHON, "pato", "Patito de cabecera", "Recuerdo de la infancia."),
			gorro(Rareza.MECHON, "peine", "Peine clavado", "Un intento con más valor que éxito."),
			objeto(Rareza.MECHON, "Zanahorias de gimnasio", Items.GOLDEN_CARROT, 24, "Las favoritas de Iker."),
			objeto(Rareza.MECHON, "Etiqueta para mascotas", Items.NAME_TAG, 2, "Para que todos conozcan su nombre."),
			objeto(Rareza.MECHON, "Silla de montar heredada", Items.SADDLE, 1, "Una pieza con mucha historia."),
			gorro(Rareza.MELENA, "gafas", "Gafas de calvo distinguido", "La actitud es la mitad del estilo."),
			gorro(Rareza.MELENA, "afro", "Afro de los setenta", "Un recuerdo de otra época."),
			gorro(Rareza.MELENA, "copa", "Chistera de la casa", "Calvo, pero con clase."),
			gorro(Rareza.MELENA, "helice", "Gorra con hélice", "No vuela, pero se ha intentado."),
			objeto(Rareza.MELENA, "Maleta sin fondo", Items.SHULKER_BOX, 1, "Tiene sitio para todos los peines."),
			objeto(Rareza.MELENA, "Segunda oportunidad", Items.TOTEM_OF_UNDYING, 1, "El pelo no la tuvo."),
			gorro(Rareza.CALVA, "corona", "Corona del Rey Calvo", "Pesa más que una melena."),
			gorro(Rareza.CALVA, "halo", "Halo de San Calvo", "Patrón de las cabezas pulidas."),
			objeto(Rareza.CALVA, "Lingote de calva pura", Items.NETHERITE_INGOT, 1, "Pulido a mano."),
			new Premio(Rareza.CALVA, "El bote: 1000 monedas", () -> vestir(new ItemStack(Items.GOLD_BLOCK), Rareza.CALVA, "El bote"), null, 1000, 0),
			new Premio(Rareza.PELUSILLA, "Tirada gratis", () -> Botonera.con(vestir(new ItemStack(Items.PAPER), Rareza.PELUSILLA, "Tirada gratis"), "premio_tirada"), null, 0, 1)
		));
		for (Aura a : AURAS) {
			l.add(new Premio(a.rareza, a.nombre, () -> vestir(new ItemStack(Items.NETHER_STAR), a.rareza, a.nombre), a, 0, 0));
		}
		return List.copyOf(l);
	}

	static Premio sacar(RandomSource azar, boolean seguroDorado) {
		Rareza r = Rareza.CALVA;
		if (!seguroDorado) {
			int n = azar.nextInt(100);
			for (Rareza q : Rareza.values()) {
				n -= q.peso;
				if (n < 0) {
					r = q;
					break;
				}
			}
		}
		Rareza sale = r;
		List<Premio> posibles = TODOS.stream().filter(p -> p.rareza == sale).toList();
		return posibles.get(azar.nextInt(posibles.size()));
	}

	static List<Premio> de(Rareza r) {
		return TODOS.stream().filter(p -> p.rareza == r).toList();
	}

	/** Los que se llevan en la cabeza, del más común al más raro. */
	static List<Premio> gorros() {
		return GORROS;
	}

	static Aura aura(String clave) {
		return AURAS.stream().filter(a -> a.clave.equals(clave)).findFirst().orElse(null);
	}
}
