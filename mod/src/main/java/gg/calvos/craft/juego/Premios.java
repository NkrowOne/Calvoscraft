package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import java.util.List;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;

/** Lo que puede salir de cada cápsula de la Calvomática. Nada da ventaja en las peleas entre jugadores: son adornos, aspectos, caprichos y ayudas para construir. */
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

	/** Las clases de cápsula. Las tiradas gratis solo valen en la clásica; cada una lleva su propia cuenta para el ultrarraro seguro. */
	public enum Capsula {
		CLASICA("Clásica", "Cápsula clásica", "Gorros, auras y materiales", 100), FERIA("De feria", "Cápsula de feria", "Instrumentos y complementos", 150), ARMAS("De armas", "Cápsula de armas", "Armas exclusivas y munición", 250);

		public final String corto, nombre, que;
		public final int precio;

		Capsula(String corto, String nombre, String que, int precio) {
			this.corto = corto;
			this.nombre = nombre;
			this.que = que;
			this.precio = precio;
		}

		/** Como se escribe en los comandos y en la cuenta. */
		public String clave() {
			return this.name().toLowerCase(java.util.Locale.ROOT);
		}

		static Capsula de(String clave) {
			for (Capsula c : values()) {
				if (c.clave().equals(clave)) {
					return c;
				}
			}
			return CLASICA;
		}
	}

	/** Estela de partículas que rodea la cabeza del jugador. */
	/**
	 * @param color el de su nombre; @param precio en monedas, o 0 si no se vende; @param que lo que se ve; @param efecto cómo es y cómo se mueve ({@link Auras})
	 */
	public record Aura(String clave, String nombre, Rareza rareza, int color, int precio, String que, Auras.Efecto efecto) {
	}

	/** Un objeto, un aura, monedas, tiradas gratis (suyas o de las tragaperras), un arma, algo de feria o reparaciones; {@code icono} es lo que se enseña al abrir la cápsula. */
	public record Premio(Capsula capsula, Rareza rareza, String nombre, Supplier<ItemStack> icono, Aura aura, int monedas, int fichas, Armas.Arma arma, Feria.Objeto feria, int arreglos, int tragaperras) {
		Premio(Capsula capsula, Rareza rareza, String nombre, Supplier<ItemStack> icono, Aura aura, int monedas, int fichas, Armas.Arma arma, Feria.Objeto feria, int arreglos) {
			this(capsula, rareza, nombre, icono, aura, monedas, fichas, arma, feria, arreglos, 0);
		}

		Premio(Rareza rareza, String nombre, Supplier<ItemStack> icono, Aura aura, int monedas, int fichas) {
			this(Capsula.CLASICA, rareza, nombre, icono, aura, monedas, fichas, null, null, 0);
		}

		/** Tiradas gratis para las tragaperras. */
		Premio(Rareza rareza, String nombre, Supplier<ItemStack> icono, int tragaperras) {
			this(Capsula.CLASICA, rareza, nombre, icono, null, 0, 0, null, null, 0, tragaperras);
		}

		Premio en(Capsula c) {
			return new Premio(c, this.rareza, this.nombre, this.icono, this.aura, this.monedas, this.fichas, this.arma, this.feria, this.arreglos, this.tragaperras);
		}
	}

	public static final List<Aura> AURAS = List.of(
		new Aura("musica", "Melodía", Rareza.MECHON, 0x7FE8A0, 0, "Notas de colores suben a tu alrededor.", Auras::melodia),
		new Aura("petalos", "Cerezo", Rareza.MECHON, 0xFFB7DB, 0, "Pétalos de cerezo caen sobre ti.", Auras::cerezo),
		new Aura("amor", "Corazones", Rareza.MELENA, 0xFF7285, 0, "Corazones que laten junto a tu cabeza.", Auras::corazones),
		new Aura("fuego", "Llamas", Rareza.MELENA, 0xFF9A3C, 0, "Un círculo de fuego arde a tus pies.", Auras::llamas),
		new Aura("brillo", "Destellos", Rareza.CALVA, 0xFFD95A, 0, "Brillos dorados por todo tu cuerpo.", Auras::destellos)
	);

	private static final List<Premio> TODOS = lista();
	/** Con qué se compara un gorro: con su nombre de serie, que un yunque no cambia. */
	static boolean esGorro(Premio p) {
		return p.capsula == Capsula.CLASICA && GORROS.contains(p);
	}

	private static final List<Premio> GORROS = TODOS.stream().filter(p -> p.capsula == Capsula.CLASICA && p.icono.get().get(DataComponents.ITEM_MODEL).getPath().startsWith("gorro_")).toList();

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
			ItemStack i = vestir(new ItemStack(Items.PAPER), r, nombre, frase, "Clic derecho para ponerte el gorro: será solo tuyo");
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "gorro_" + clave));
			i.set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setSwappable(true).build());
			i.set(DataComponents.MAX_STACK_SIZE, 1);
			return i;
		}, null, 0, 0);
	}

	/** Tiradas gratis para las tragaperras del Casino. */
	private static Premio tragaperras(Rareza r, int cuantas) {
		return new Premio(r, "Tragaperras: " + cuantas + " tiradas gratis", () -> Botonera.con(vestir(new ItemStack(Items.PAPER), r, "Tiradas gratis", "Para las tragaperras del Casino."), "premio_tragaperras"), cuantas);
	}

	private static List<Premio> lista() {
		List<Premio> l = new java.util.ArrayList<>(List.of(
			objeto(Rareza.PELUSILLA, "Bocadillo de calamares", Items.COOKED_COD, 16, "Se sirve con limón."),
			objeto(Rareza.PELUSILLA, "Champú caducado", Items.EXPERIENCE_BOTTLE, 12, "No se ha echado en falta."),
			objeto(Rareza.PELUSILLA, "Ovillo de pelusas", Items.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE), 32, "Suaves y de origen desconocido."),
			objeto(Rareza.PELUSILLA, "Farolillos de feria", Items.LANTERN, 16, "Iluminan toda una parcela."),
			objeto(Rareza.PELUSILLA, "Cohetes de feria", Items.FIREWORK_ROCKET, 16, "Para las grandes ocasiones."),
			objeto(Rareza.PELUSILLA, "Cristal de escaparate", Items.GLASS, 48, "Ideal para una casa de diseño."),
			new Premio(Rareza.PELUSILLA, "Calderilla: ¤60", () -> vestir(new ItemStack(Items.GOLD_NUGGET), Rareza.PELUSILLA, "Calderilla"), null, 60, 0),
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
			new Premio(Rareza.CALVA, "El bote: ¤1000", () -> vestir(new ItemStack(Items.GOLD_BLOCK), Rareza.CALVA, "El bote"), null, 1000, 0),
			new Premio(Rareza.PELUSILLA, "Tirada gratis", () -> Botonera.con(vestir(new ItemStack(Items.PAPER), Rareza.PELUSILLA, "Tirada gratis"), "premio_tirada"), null, 0, 1),
			new Premio(Rareza.MECHON, "2 tiradas gratis", () -> Botonera.con(vestir(new ItemStack(Items.PAPER), Rareza.MECHON, "Tiradas gratis"), "premio_tirada"), null, 0, 2),
			tragaperras(Rareza.PELUSILLA, 2),
			tragaperras(Rareza.MECHON, 5)
		));
		for (Aura a : AURAS) {
			l.add(new Premio(a.rareza, a.nombre, () -> vestir(new ItemStack(Items.NETHER_STAR), a.rareza, a.nombre), a, 0, 0));
		}
		Stream.of(
			objeto(Rareza.PELUSILLA, "Traca de fin de fiesta", Items.FIREWORK_ROCKET, 24, "Para terminar la noche a lo grande."),
			objeto(Rareza.PELUSILLA, "Barquillos", Items.COOKIE, 24, "Recién hechos."),
			objeto(Rareza.PELUSILLA, "Tarta de cumpleaños", Items.CAKE, 1, "Hay para todos."),
			objeto(Rareza.PELUSILLA, "Guirnalda de faroles", Items.LANTERN, 24, "Para iluminar una caseta."),
			new Premio(Rareza.PELUSILLA, "Bolsa de feria: ¤90", () -> vestir(new ItemStack(Items.GOLD_NUGGET), Rareza.PELUSILLA, "Bolsa de feria"), null, 90, 0),
			tragaperras(Rareza.PELUSILLA, 4)
		).map(p -> p.en(Capsula.FERIA)).forEach(l::add);
		Feria.TODOS.stream().filter(Feria.Objeto::enCapsula).map(o -> new Premio(Capsula.FERIA, o.rareza(), o.nombre(), () -> Feria.objeto(o), null, 0, 0, null, o, 0)).forEach(l::add);
		Stream.of(
			objeto(Rareza.PELUSILLA, "Carcaj de reserva", Items.ARROW, 64, "Flechas para varias noches."),
			objeto(Rareza.PELUSILLA, "Flechas de luz", Items.SPECTRAL_ARROW, 24, "Señalan a quien alcanzan."),
			objeto(Rareza.PELUSILLA, "Frascos de experiencia", Items.EXPERIENCE_BOTTLE, 24, "Para encantar o reparar."),
			objeto(Rareza.PELUSILLA, "Manzanas del campeón", Items.GOLDEN_APPLE, 2, "Para antes de un combate difícil."),
			new Premio(Rareza.PELUSILLA, "Soldada: ¤150", () -> vestir(new ItemStack(Items.GOLD_NUGGET), Rareza.PELUSILLA, "Soldada"), null, 150, 0),
			tragaperras(Rareza.PELUSILLA, 6),
			new Premio(Capsula.ARMAS, Rareza.MECHON, "Reparación gratis", () -> vestir(new ItemStack(Items.ANVIL), Rareza.MECHON, "Reparación gratis", "Para usarla en el Taller."), null, 0, 0, null, null, 1),
			objeto(Rareza.MECHON, "Cargas de viento", Items.WIND_CHARGE, 16, "Para saltar o empujar."),
			objeto(Rareza.MELENA, "Tótem de repuesto", Items.TOTEM_OF_UNDYING, 1, "Te salva una vez.")
		).map(p -> p.en(Capsula.ARMAS)).forEach(l::add);
		Armas.TODAS.stream().filter(a -> a.como() == null).map(a -> new Premio(Capsula.ARMAS, a.rareza(), a.nombre(), () -> Armas.muestra(a), null, 0, 0, a, null, 0)).forEach(l::add);
		return List.copyOf(l);
	}

	static Premio sacar(Capsula capsula, RandomGenerator azar, boolean seguroDorado) {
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
		List<Premio> posibles = de(capsula, r);
		return posibles.get(azar.nextInt(posibles.size()));
	}

	static List<Premio> de(Capsula c, Rareza r) {
		return TODOS.stream().filter(p -> p.capsula == c && p.rareza == r).toList();
	}

	/** Lo que puede salir cada premio de ese nivel. */
	static String cada(Capsula c, Rareza r) {
		return String.format(java.util.Locale.of("es"), "%.1f %%", r.peso / (double) Math.max(1, de(c, r).size()));
	}

	/** Los que se llevan en la cabeza, del más común al más raro. */
	static List<Premio> gorros() {
		return GORROS;
	}

	static Aura aura(String clave) {
		return Auras.de(clave);
	}
}
