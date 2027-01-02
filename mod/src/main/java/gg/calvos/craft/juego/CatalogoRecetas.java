package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;

/** Cómo se ordenan las recetas: los apartados de cada tema y, en cada uno, un modelo por tarjeta con sus colores, maderas o materiales dentro. */
final class CatalogoRecetas {
	/** Los de cada tema, en el orden en que se prueban: el último se queda con lo demás. Dentro, los objetos salen en el orden de sus palabras. */
	enum Apartado {
		SALON(Recetas.Tema.MUEBLES, "Salón", "Sofás, cortinas y chimenea", "casa:sofa_rojo", "rojo", ":sofa_", ":sillon_", "chimenea", "television", "acuario", ":cortina_", "(?<!moss)_carpet$", "(?<!with)_cushion$", "consola", "portatil", "reloj_pie", "jukebox", "canvas_rug", "tatami"),
		DORMITORIO(Recetas.Tema.MUEBLES, "Dormitorio", "Camas, mesillas y cómodas", "blue_bed", "azul", "_bed$", "end_table", "dresser", "tsa:.*cabinet", "sleeping_bag"),
		COCINA(Recetas.Tema.MUEBLES, "Cocina", "Encimeras y electrodomésticos", "casa:horno", "cian", ":encimera", ":cajonera", ":fregadero", ":placa_", ":armario_", ":horno", "nevera", "campana", "microondas", "freidora", "farmersdelight:.*cabinet", "farmersdelight:stove", "cooking_pot", "skillet", "cutting_board", "tarro_"),
		BANO(Recetas.Tema.MUEBLES, "Baño", "Bañera, ducha e inodoro", "casa:banera", "azul", "banera", "ducha", "inodoro", "espejo", "towel", "jabon", "papel_"),
		JARDIN(Recetas.Tema.MUEBLES, "Jardín", "Plantas, bancos y fuentes", "casa:arbol_topiario", "rojo", "fuente", "arbol_", "bonsai", ":jardinera", "park_bench", "picnic", "cactus_", "yuca", "poto$", "cajon_", "flower_pot", "stump", "wind_chime", "moss_carpet"),
		ASIENTOS(Recetas.Tema.MUEBLES, "Mesas y asientos", "Sillas, taburetes y bancos", "tsa:oak_table", "naranja", ":silla_", "taburete", "_chair", "(?<!carpentry)_table", "desk", "_bench$"),
		ALMACENAJE(Recetas.Tema.MUEBLES, "Almacenaje", "Estanterías, baldas y cofres", "bookshelf", "rojo", "bookshelf", "_shelf$", "sidetable", "[:_]chest$", "barrel$", "basket", "cardboard", "display_case", "tool_rack", "mailbox", "trashcan"),
		ILUMINACION(Recetas.Tema.MUEBLES, "Iluminación", "Lámparas, faroles y velas", "casa:lampara_amarillo", "amarillo", ":lampara", "aplique", "farol", "lantern", "torch", "candle", "brazier", "campfire", "ghost_light", "end_crystal"),
		ESTATUAS(Recetas.Tema.MUEBLES, "Estatuas y carteles", "También estandartes y señales", "polydecorations:quartz_statue", "rojo", "statue", "banner$", "_sign$", "sign_post", "armor_stand"),
		ADORNOS(Recetas.Tema.MUEBLES, "Adornos", "Cuadros, geodas y ajedrez", "casa:geoda_amatista", "blanco", "geoda", "globe", "painting", "item_frame", "decorated_pot", "chess", "coin", "ingots", "document", ""),

		ESCALERAS(Recetas.Tema.CONSTRUCCION, "Escaleras y losas", "De madera, piedra o color", "stone_brick_stairs", "azul", "stairs$", "_slab$"),
		VALLAS(Recetas.Tema.CONSTRUCCION, "Vallas y muros", "También barrotes y cadenas", "oak_fence", "azul", "_fence$", "fence_gate$", "_wall$", "bars$", "chain$"),
		PUERTAS(Recetas.Tema.CONSTRUCCION, "Puertas y trampillas", "Y la escalera de mano", "oak_door", "azul", "_door$", "trapdoor$", "ladder"),
		MADERA(Recetas.Tema.CONSTRUCCION, "Madera", "Troncos y tablones", "oak_planks", "azul", "planks", "_log$", "_wood$", "bamboo", "_stem$", "hyphae$", "creaking"),
		TRABAJO(Recetas.Tema.CONSTRUCCION, "Puestos de trabajo", "Mesas, hornos y yunque", "crafting_table", "azul", "crafting_table", "furnace", "smoker", "_table$", "anvil", "stonecutter", "grindstone", "loom", "composter", "cauldron", "brewing_stand", "beacon", "lectern", "beehive"),
		CRISTAL(Recetas.Tema.CONSTRUCCION, "Cristal", "Bloques y paneles", "light_blue_stained_glass", "azul claro", "glass"),
		COLOR(Recetas.Tema.CONSTRUCCION, "Bloques de color", "Lana, hormigón y terracota", "orange_wool", "naranja", "wool$", "concrete", "terracotta"),
		METAL(Recetas.Tema.CONSTRUCCION, "Metal y minerales", "Cobre, hierro y diamante", "copper_block", "azul", "copper", "iron_", "gold_", "diamond_", "emerald_", "lapis", "netherite_", "coal_", "raw_", "amethyst", "redstone_block"),
		PIEDRA(Recetas.Tema.CONSTRUCCION, "Piedra y ladrillo", "Lisa, pulida y cincelada", "stone_bricks", "azul", "stone", "brick", "tuff", "granite", "diorite", "andesite", "deepslate", "basalt", "quartz", "prismarine", "cinnabar", "sulfur", "purpur", "mud", "tiles"),
		OTROS(Recetas.Tema.CONSTRUCCION, "Otros bloques", "Hielo, nieve y miel", "honey_block", "morado", ""),

		DULCES(Recetas.Tema.COMIDA, "Dulces", "Tartas, galletas y helados", "cake", "", "cake$", "(?<!shepherds)_pie", "cake", "cookie", "popsicle", "custard", "honey_bottle"),
		BEBIDAS(Recetas.Tema.COMIDA, "Bebidas", "Zumos, cerveza y vino", "honey_bottle", "", "juice", "cider", "cocoa", "milk_bottle", "brewery"),
		POCIONES(Recetas.Tema.COMIDA, "Pociones", "Para beber o arrojar", "brewing_stand", "", "potion"),
		HUERTO(Recetas.Tema.COMIDA, "Huerto", "Verduras, semillas y cajas", "carrot", "", ":(carrot|potato|beetroot|cabbage|tomato|onion|rice)$", "melon_slice", "pumpkin_slice", "leaf", "seeds", "panicle", "crate", "bale", "rice_bag", "straw$", "bark", "compost", "canvas"),
		INGREDIENTES(Recetas.Tema.COMIDA, "Ingredientes", "Carnes, masas y salsas", "farmersdelight:wheat_dough", "", "dough", "pasta$", "crust", "sauce", "(?<!roll)_slice$", "minced", "patty", "cuts$", "(?<!roasted_mutton)_chops$", ":(cooked_)?bacon$"),
		PLATOS(Recetas.Tema.COMIDA, "Platos", "Sopas, asados y ensaladas", "mushroom_stew", "", "hamburger", "stew", "soup", "salad", "sandwich", "pasta", "noodles", "rice", "roll", "_block$", ""),

		HERRAMIENTAS(Recetas.Tema.EQUIPO, "Herramientas", "Picos, hachas y palas", "iron_pickaxe", "hierro", "pickaxe", "_axe$", "shovel", "_hoe$", "knife"),
		ARMAS(Recetas.Tema.EQUIPO, "Armas", "Espadas, lanzas y arcos", "iron_sword", "hierro", "sword", "spear", ":mace", ":bow", "crossbow", "arrow", "shield"),
		ARMADURAS(Recetas.Tema.EQUIPO, "Armaduras", "Para ti y tus monturas", "iron_chestplate", "hierro", "helmet", "chestplate", "leggings", "boots", "armor"),
		UTILES(Recetas.Tema.EQUIPO, "Útiles", "Cubo, caña y brújula", "compass", "rojo", "");

		final Recetas.Tema tema;
		final String nombre, ayuda, icono;
		/** El color o el material que se enseña de cada modelo. */
		private final String gusta;
		private final List<Pattern> palabras;

		Apartado(Recetas.Tema tema, String nombre, String ayuda, String icono, String gusta, String... palabras) {
			this.tema = tema;
			this.nombre = nombre;
			this.ayuda = ayuda;
			this.icono = icono;
			this.gusta = gusta;
			this.palabras = Arrays.stream(palabras).map(Pattern::compile).toList();
		}

		/** La foto de su estancia, si la tiene. */
		String foto() {
			return this.tema == Recetas.Tema.MUEBLES ? "mueble_" + this.name().toLowerCase(java.util.Locale.ROOT) : null;
		}

		private int puesto(String id) {
			for (int i = 0; i < this.palabras.size(); i++) {
				if (this.palabras.get(i).matcher(id).find()) {
					return i;
				}
			}
			return -1;
		}
	}

	/** @param cuantos «16 colores», o nada si solo hay uno */
	record Modelo(String nombre, String cuantos, List<Recetas.Objeto> suyos, Recetas.Objeto muestra) {
	}

	private static final String FIN = "(?= |$)";
	private static final Pattern MADERA = Pattern.compile("(?: de)? (roble oscuro|roble pálido|roble|abeto|abedul|jungla|acacia|mangle|cerezo|álamo|bambú|carmes\\S+|distorsionad\\S+)" + FIN);
	private static final Pattern COLOR = Pattern.compile("(?: de)? (gris claro|azul claro|verde lima|blanc[oa]s?|gris(?:es)?|negr[oa]s?|marr[oó]n(?:es)?|roj[oa]s?|naranjas?|amarill[oa]s?|lima|verdes?|cian|azul(?:es)?|morad[oa]s?|magenta|rosas?|acero)" + FIN);
	private static final Pattern MATERIAL = Pattern.compile(" de (madera|cuero|cota de mallas|piedra|pedernal|cobre|hierro|oro|diamante|netherita)" + FIN);
	private static final Pattern ACABADO = Pattern.compile(" ((?:expuest|degradad|oxidad|encerad)[oa]s?)" + FIN);
	private static final Pattern DE_OTRA_COSA = Pattern.compile("wool|concrete|copper|mosaic");
	private static final Pattern POCION = Pattern.compile("^Poción( arrojadiza| persistente)?( de(?:l)?)? ?| (arrojadiz[oa]|persistente)$");
	/** Para poner los colores, las maderas y los materiales siempre en el mismo orden. */
	private static final List<String> ORDEN = List.of("blanc", "gris claro", "gris", "acero", "negr", "marr", "roj", "naranja", "amarill", "verde lima", "lima", "verde", "cian", "azul claro", "azul", "morad", "magenta", "rosa",
		"roble", "abeto", "abedul", "jungla", "acacia", "roble oscuro", "roble pálido", "mangle", "cerezo", "álamo", "bambú", "carmes", "distorsionad", "madera", "cuero", "cota de mallas", "piedra", "pedernal", "cobre", "hierro", "oro", "diamante", "netherita");

	/** El nombre sin lo que cambia, y lo que cambia. */
	private record Partido(String base, String cambia, String que) {
	}

	private CatalogoRecetas() {
	}

	static String id(Recetas.Objeto o) {
		return BuiltInRegistries.ITEM.getKey(o.icono().getItem()).toString();
	}

	static List<Apartado> de(Recetas.Tema t) {
		return Arrays.stream(Apartado.values()).filter(a -> a.tema == t).toList();
	}

	/** El apartado de ese objeto, o null si su tema no los tiene. */
	static Apartado de(Recetas.Objeto o) {
		return de(Recetas.tema(o.icono())).stream().filter(a -> a.puesto(id(o)) >= 0).findFirst().orElse(null);
	}

	/** Lo mismo de una vez para muchos: cada apartado con lo suyo, en su orden. */
	static Map<Apartado, List<Recetas.Objeto>> repartidos(List<Recetas.Objeto> todos) {
		Map<Apartado, List<Recetas.Objeto>> l = new EnumMap<>(Apartado.class);
		todos.forEach(o -> {
			Apartado a = de(o);
			if (a != null) {
				l.computeIfAbsent(a, k -> new ArrayList<>()).add(o);
			}
		});
		l.forEach((a, suyos) -> suyos.sort(Comparator.comparingInt(o -> a.puesto(id(o)))));
		return l;
	}

	/** Los de ese apartado, en su orden. */
	static List<Recetas.Objeto> suyos(Apartado a, List<Recetas.Objeto> todos) {
		List<Apartado> hermanos = de(a.tema);
		return todos.stream().filter(o -> Recetas.tema(o.icono()) == a.tema && hermanos.stream().filter(h -> h.puesto(id(o)) >= 0).findFirst().orElse(null) == a)
			.sorted(Comparator.comparingInt(o -> a.puesto(id(o)))).toList();
	}

	private static Partido partir(Recetas.Objeto o) {
		String id = id(o), n = o.nombre();
		if (id.startsWith("minecraft:") && id.endsWith("potion")) {
			String cual = POCION.matcher(n).replaceAll("").strip();
			return new Partido(id.contains("splash") ? "Poción arrojadiza" : id.contains("lingering") ? "Poción persistente" : "Poción", cual, "efectos");
		}
		if (id.startsWith("polydecorations:") && id.endsWith("_statue")) {
			return new Partido("Estatua", n.replaceFirst("^Estatua de ", ""), "materiales");
		}
		if (id.startsWith("minecraft:") && !DE_OTRA_COSA.matcher(id).find() && !MADERA.matcher(n).find()) {
			// Las de piedra son muchas: juntas, como las de madera.
			for (String[] s : new String[][] {{"stairs", "Escaleras"}, {"slab", "Losa"}, {"wall", "Muro"}}) {
				if (id.endsWith("_" + s[0])) {
					return new Partido(s[1] + " de piedra", n.replaceFirst("^\\S+ de ", ""), "piedras");
				}
			}
		}
		List<String> cambia = new ArrayList<>();
		String que = "", base = n;
		boolean equipo = Recetas.tema(o.icono()) == Recetas.Tema.EQUIPO;
		for (Pattern p : equipo ? List.of(MATERIAL, COLOR) : List.of(MADERA, COLOR, ACABADO)) {
			Matcher m = p.matcher(base);
			while (m.find()) {
				cambia.add(m.group(1));
				que = que.isEmpty() ? p == MADERA ? "maderas" : p == COLOR ? "colores" : p == MATERIAL ? "materiales" : "acabados" : "variantes";
				base = base.substring(0, m.start()) + base.substring(m.end());
				if (p != ACABADO) {
					break;
				}
				m = p.matcher(base);
				que = "acabados";
			}
		}
		base = base.replaceFirst("^(\\S+) y ", "$1 de madera y ").replaceFirst(" de$", "");
		if (id.startsWith("polydecorations:")) {
			// Hay otra mesa y otro banco, de otro mod.
			base = base.equals("Mesa") ? "Mesa sencilla" : base.equals("Banco") ? "Banco sencillo" : base;
		}
		return new Partido(base, String.join(" ", cambia), que);
	}

	private static int orden(String cambia) {
		int mejor = ORDEN.size(), largo = 0;
		for (int i = 0; i < ORDEN.size(); i++) {
			String s = ORDEN.get(i);
			if (cambia.startsWith(s) && s.length() > largo) {
				mejor = i;
				largo = s.length();
			}
		}
		return cambia.isEmpty() ? -1 : mejor;
	}

	/** Un modelo por cada grupo de objetos que solo cambian de color, madera o material. */
	static List<Modelo> modelos(List<Recetas.Objeto> l) {
		Map<String, List<Recetas.Objeto>> juntos = new LinkedHashMap<>();
		Map<Recetas.Objeto, Partido> partes = new java.util.IdentityHashMap<>();
		for (Recetas.Objeto o : l) {
			Partido p = partir(o);
			partes.put(o, p);
			juntos.computeIfAbsent(id(o).split(":")[0] + "|" + p.base, k -> new ArrayList<>()).add(o);
		}
		List<Modelo> salen = new ArrayList<>();
		juntos.values().forEach(g -> {
			if (g.size() < (id(g.getFirst()).startsWith("minecraft:") ? 3 : 2)) {
				g.forEach(o -> {
					// «Mesa dorada de roble oscuro»: si solo la hay de esa madera, sobra decirlo en la tarjeta.
					Partido p = partes.get(o);
					boolean sobra = g.size() == 1 && p.que.equals("maderas") && !id(o).startsWith("minecraft:");
					salen.add(new Modelo(sobra ? p.base : o.nombre(), "", List.of(o), o));
				});
				return;
			}
			List<Recetas.Objeto> suyos = g.stream().sorted(Comparator.comparingInt(o -> orden(partes.get(o).cambia))).toList();
			Partido p = suyos.stream().map(partes::get).filter(x -> !x.que.isEmpty()).findFirst().orElse(partes.get(suyos.getFirst()));
			Recetas.Tema t = Recetas.tema(suyos.getFirst().icono());
			String gusta = de(t).stream().filter(a -> a.puesto(id(suyos.getFirst())) >= 0).findFirst().map(a -> a.gusta).orElse("azul");
			Recetas.Objeto muestra = suyos.stream().filter(o -> !gusta.isEmpty() && orden(partes.get(o).cambia) == orden(gusta)).findFirst().orElse(suyos.getFirst());
			salen.add(new Modelo(p.base, suyos.size() + " " + (p.que.isEmpty() ? "variantes" : p.que), suyos, muestra));
		});
		return salen;
	}

	/** Los de un modelo, cada uno con lo que lo distingue: «Azul claro», «Roble oscuro». */
	static List<Modelo> variantes(Modelo m) {
		return m.suyos.stream().map(o -> {
			String c = partir(o).cambia;
			return new Modelo(c.isEmpty() ? o.nombre() : Character.toUpperCase(c.charAt(0)) + c.substring(1), "", List.of(o), o);
		}).toList();
	}
}
