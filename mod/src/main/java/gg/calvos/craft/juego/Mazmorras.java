package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Plano;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * Las mazmorras de Roguelike Dungeons: lejos de la ciudad y con sus tesoros en español.
 * El mod decide el sitio por su cuenta, sin pasar por la generación de estructuras, y lleva los nombres escritos en inglés.
 */
public final class Mazmorras {
	/** Lo que puede extenderse una mazmorra desde su torre, con holgura. */
	private static final int ALCANCE = 250;
	/** Lo que ocupa el barrio norte: el NORTE de {@link Plano}. */
	private static final int NORTE = 120;
	/** Lo que se dedica a construirlas en cada tick, en nanosegundos. La última sala empezada se termina aunque se pase. */
	public static final long POR_TICK = 5_000_000;

	/** Piezas de armadura: nombre y terminación de sus adjetivos. */
	private static final Map<String, String[]> PIEZAS = Map.ofEntries(
		pieza("Bonnet", "Gorro", "o"), pieza("Coif", "Cofia", "a"), pieza("Sallet", "Celada", "a"), pieza("Helm", "Yelmo", "o"), pieza("Visor", "Visera", "a"),
		pieza("Shoes", "Zapatos", "os"), pieza("Greaves", "Grebas", "as"), pieza("Sabatons", "Escarpes", "os"), pieza("Boots", "Botas", "as"),
		pieza("Stompers", "Zapatones", "os"), pieza("Pantaloons", "Pantalones", "os"), pieza("Chausses", "Calzas", "as"), pieza("Leg-plates", "Quijotes", "os"),
		pieza("Leggings", "Perneras", "as"), pieza("Leg-guards", "Musleras", "as"), pieza("Tunic", "Túnica", "a"), pieza("Hauberk", "Cota de malla", "a"),
		pieza("Cuirass", "Coraza", "a"), pieza("Plate", "Peto", "o"), pieza("Soul cage", "Jaula de almas", "a")
	);
	private static final Map<String, String> CALIDADES = Map.of(
		"Surplus", "usad", "Riveted", "remachad", "Tarnished", "deslustrad", "Gothic", "gótic", "Jewelled", "enjoyad", "Crystal", "cristalin", "Ornate", "ornamentad",
		"Strange", "extrañ"
	);
	private static final Map<String, String> VIRTUDES = Map.of(
		"of Diving", "de buceo", "of Deflection", "de desvío", "of Defense", "de defensa", "of Warding", "de protección", "of Lightness", "de ligereza",
		"of Integrity", "de resistencia", "of Flamewarding", "contra el fuego"
	);
	private static final Map<String, String> TEXTOS = Map.ofEntries(
		Map.entry("Soul Spade", "Pala de almas"), Map.entry("Grave Spade", "Pala de sepulturero"),
		Map.entry("Crystal Head Axe", "Hacha con filo de cristal"), Map.entry("Woodland Hatchet", "Hachuela del bosque"),
		Map.entry("Crystal Pick of Precision", "Pico de cristal de precisión"), Map.entry("Crystal Pick of Prospecting", "Pico de cristal de prospección"),
		Map.entry("Crystal Pick", "Pico de cristal"), Map.entry("Case Hardened Pick of Precision", "Pico templado de precisión"),
		Map.entry("Case Hardened Pick of Prospecting", "Pico templado de prospección"), Map.entry("Case Hardened Pick", "Pico templado"),
		Map.entry("Eldritch Blade of Plundering", "Espada arcana del saqueo"), Map.entry("The loot taker", "La que se queda con el botín"),
		Map.entry("Eldritch Blade of the Inferno", "Espada arcana del infierno"), Map.entry("From the fiery depths", "Traída de las profundidades en llamas"),
		Map.entry("Eldritch Blade", "Espada arcana"), Map.entry("Rune Etched", "Con runas grabadas"),
		Map.entry("Tempered Blade", "Espada templada"), Map.entry("Highly Durable", "Muy resistente"),
		Map.entry("Yew Longbow", "Arco largo de tejo"), Map.entry("Superior craftsmanship", "De factura superior"),
		Map.entry("Laminated Bow", "Arco laminado"), Map.entry("Highly polished", "Pulido con esmero"),
		Map.entry("Recurve Bow", "Arco recurvo"), Map.entry("Beautifully crafted", "Hecho con gran belleza"),
		Map.entry("Eldritch Bow", "Arco arcano"), Map.entry("Warm to the touch", "Cálido al tacto"),
		Map.entry("Greymerk's Hatchet", "Hachuela de Greymerk"), Map.entry("Pointlessly sharp", "Afilada sin necesidad"),
		Map.entry("Null Pointer", "Puntero nulo"), Map.entry("Exceptional", "Excepcional"),
		Map.entry("Battle Sign", "Cartel de batalla"), Map.entry("\"That's what you get!\"", "«¡Es lo que te mereces!»"),
		Map.entry("White Russian", "Ruso blanco"), Map.entry("The dude's favourite", "El favorito del Nota"),
		Map.entry("Oatmeal Cookie", "Galleta de avena"), Map.entry("Perfect for elevensies", "Perfecta para media mañana"),
		Map.entry("Farland Travellers", "Botas de las Tierras Lejanas"), Map.entry("Indeed!", "¡En efecto!"),
		Map.entry("Digging Feesh", "Pez excavador"), Map.entry("Feesh are not efeeshent for digging", "Los peces no son eficientes para excavar"),
		Map.entry("Battle Sub", "Bocadillo de combate"), Map.entry("With extra pastrami", "Con extra de pastrami"),
		Map.entry("Windforce", "Fuerza del viento"), Map.entry("Found on many battlefields", "Visto en muchos campos de batalla"),
		Map.entry("Legendary Stick", "Palo legendario"), Map.entry("\"Really?!\"", "«¿En serio?»"),
		Map.entry("Hot Potato", "Patata caliente"), Map.entry("All a hermit needs", "Todo lo que necesita un ermitaño"),
		Map.entry("Darkroast Beans", "Café muy tostado"), Map.entry("\"Mmmm... Dark Roast\"", "«Mmm... Bien tostado»"),
		Map.entry("Burning Bow", "Arco ardiente"),
		Map.entry("Cactus", "Tequila"), Map.entry("Liquid sunrise", "Amanecer líquido"),
		Map.entry("Laudanum", "Láudano"), Map.entry("A medicinal tincture.", "Una tintura medicinal"),
		Map.entry("Moonshine", "Aguardiente casero"), Map.entry("bootleg", "De contrabando"),
		Map.entry("Wormwood", "Ajenjo"), Map.entry("Vile Mixture", "Mezcla repugnante"),
		Map.entry("Animus", "Ánimus"), Map.entry("A swirling red storm", "Un torbellino rojo"),
		Map.entry("Vitae", "Vitae"), Map.entry("Essence of life", "Esencia de vida"),
		Map.entry("Stout", "Cerveza negra"), Map.entry("\"It's Good for You\"", "«Te sienta bien»"),
		Map.entry("Nectar", "Néctar"), Map.entry("A Floral extract.", "Un extracto de flores"),
		Map.entry("Coffee", "Café"), Map.entry("A darkroast bean brew.", "De grano muy tostado"),
		Map.entry("Luma", "Luma"), Map.entry("A glowstone extract.", "Un extracto de piedra luminosa")
	);

	private Mazmorras() {
	}

	private static Map.Entry<String, String[]> pieza(String ingles, String espanol, String fin) {
		return Map.entry(ingles, new String[] {espanol, fin});
	}

	/** Ni debajo de la ciudad ni asomando en sus alrededores. El sitio del barrio norte se respeta también antes de construirlo. */
	public static boolean cabe(ChunkPos c) {
		int x = c.getMiddleBlockX(), z = c.getMiddleBlockZ();
		if (z < 0 && !Plano.ampliada()) {
			z = Math.min(z + NORTE, -1);
		}
		return Plano.radio(x, z) > Plano.MEZCLA + ALCANCE;
	}

	/** Si esa zona y sus vecinas, hasta esa distancia, ya se pueden leer sin esperar. */
	public static boolean lista(Level nivel, int x, int z, int lejos) {
		if (nivel instanceof ServerLevel servidor) {
			for (int i = -lejos; i <= lejos; i++) {
				for (int k = -lejos; k <= lejos; k++) {
					if (servidor.getChunkSource().getChunkNow(x + i, z + k) == null) {
						return false;
					}
				}
			}
		}
		return true;
	}

	/** Construye en orden hasta agotar el tiempo. Devuelve si queda algo para el tick siguiente. */
	public static boolean repartir(Stream<Object> obras, Consumer<Object> construir, long fin) {
		Iterator<Object> i = obras.iterator();
		while (System.nanoTime() - fin < 0 && i.hasNext()) {
			construir.accept(i.next());
		}
		return i.hasNext();
	}

	/** Traduce un nombre o una descripción, con su código de color si lo lleva. Lo que no conoce lo deja igual. */
	public static String traducir(String texto) {
		String color = texto.startsWith("§") && texto.length() > 1 ? texto.substring(0, 2) : "";
		String limpio = texto.substring(color.length()).strip();
		String fijo = TEXTOS.get(limpio);
		return fijo != null ? color + fijo : color.isEmpty() ? armadura(limpio, texto) : texto;
	}

	/** Las armaduras se nombran juntando calidad, pieza y virtud: «Gothic Helm of Defense». */
	private static String armadura(String limpio, String original) {
		int corte = limpio.indexOf(' ');
		String calidad = corte < 0 ? null : CALIDADES.get(limpio.substring(0, corte));
		String resto = calidad == null ? limpio : limpio.substring(corte + 1).strip();
		int de = resto.indexOf(" of ");
		String virtud = de < 0 ? "" : VIRTUDES.get(resto.substring(de + 1));
		String[] pieza = PIEZAS.get(de < 0 ? resto : resto.substring(0, de).strip());
		if (pieza == null || virtud == null) {
			return original;
		}
		return (pieza[0] + (calidad == null ? "" : " " + calidad + pieza[1]) + " " + virtud).strip();
	}
}
