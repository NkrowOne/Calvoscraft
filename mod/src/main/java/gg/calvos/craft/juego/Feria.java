package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.Premios.Rareza;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Los instrumentos y los objetos de feria: se llevan en la mano y se usan con clic derecho. En los instrumentos, la altura a la que se mira es la nota, y agachado suena una melodía.
 * Son de quien los ha conseguido: otro jugador no puede usarlos, y su dueño no los pierde (ver {@link Propio}). Los modelos salen de herramientas/generar_armas.py.
 */
public final class Feria {
	private static final String MARCA = "calvoscraft_feria";
	/** La escala, en semitonos desde el fa sostenido más grave de los bloques de notas, que se toca como un do. */
	private static final int[] ESCALA = {0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23, 24};
	private static final String[] NOTAS = {"Do", "Re", "Mi", "Fa", "Sol", "La", "Si"};
	/** Hasta dónde se inclina la vista para la nota más grave y la más aguda. */
	private static final float VISTA = 45;
	private static final float VOLUMEN = 1.6F;

	enum Clase { INSTRUMENTO, JUGUETE, ESPALDA }

	/**
	 * @param uso lo que hace el brazo mientras se mantiene pulsado; @param espera ticks entre un uso y otro
	 * @param como cómo se consigue el que no se vende, o null
	 * @param precio el suyo, en monedas, o 0 si cuesta lo que su rareza. El que lo tiene no sale en la cápsula ni se canjea por vales
	 */
	record Objeto(String clave, String nombre, Rareza rareza, Clase clase, ItemUseAnimation uso, int espera, String que, String como, int precio) {
		Objeto(String clave, String nombre, Rareza rareza, Clase clase, ItemUseAnimation uso, int espera, String que, String como) {
			this(clave, nombre, rareza, clase, uso, espera, que, como, 0);
		}

		Objeto por(int precio) {
			return new Objeto(this.clave, this.nombre, this.rareza, this.clase, this.uso, this.espera, this.que, this.como, precio);
		}

		/** Si puede tocar en la cápsula de feria y canjearse por vales. */
		boolean enCapsula() {
			return this.como == null && this.precio == 0;
		}

		/** Si al usarlo sale de la mano: ver {@link Suelto}. */
		boolean suelto() {
			return SUELTOS.contains(this.clave);
		}

		String modelo() {
			return "calvoscraft:arma/" + this.clave;
		}

		/** Si se puede llevar a la espalda: los complementos y la guitarra. */
		boolean espalda() {
			return this.clase == Clase.ESPALDA || this.clave.equals("guitarra");
		}
	}

	private static final Set<String> SUELTOS = Set.of("avion", "cojin", "balon", "caja_sorpresa", "tarta_nata", "cometa_tiburon", "platillo", "bola_disco", "dragon_papel", "disfraz_dino", "tiovivo", "detonador");

	static final List<Objeto> TODOS = List.of(
		new Objeto("trompeta", "Trompeta", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 2, "Mantén el clic derecho y mueve el ratón arriba y abajo para cambiar de nota.", null),
		new Objeto("castanuelas", "Castañuelas", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Un golpe por clic. Agáchate para tocar un ritmo de sevillanas.", null),
		new Objeto("cencerro", "Cencerro", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 10, "Los animales cercanos te siguen durante unos segundos.", null),
		new Objeto("silbato", "Silbato", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 30, "Tus mascotas cercanas acuden a tu lado, salvo las que están sentadas.", null),
		new Objeto("matasuegras", "Matasuegras", Rareza.MECHON, Clase.JUGUETE, ItemUseAnimation.TOOT_HORN, 14, "Se desenrolla al soplar.", null),
		new Objeto("pompero", "Pompero", Rareza.MECHON, Clase.JUGUETE, ItemUseAnimation.TOOT_HORN, 8, "Sopla y salen pompas de jabón.", null),
		new Objeto("tambor", "Tambor", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Mira hacia abajo para el bombo, al frente para la caja y hacia arriba para el aro.", null),
		new Objeto("guitarra", "Guitarra española", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 3, "Cada clic es un acorde. Mira más arriba para tocarlo más agudo.", null),
		new Objeto("gaita", "Gaita", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 2, "Mantén el clic derecho y mueve el ratón arriba y abajo para cambiar de nota. El roncón la acompaña.", null),
		new Objeto("confeti", "Cañón de confeti", Rareza.MELENA, Clase.JUGUETE, ItemUseAnimation.NONE, 30, "Lanza confeti hacia donde miras.", null),
		new Objeto("pistola", "Pistola de agua", Rareza.MELENA, Clase.JUGUETE, ItemUseAnimation.NONE, 4, "Apaga el fuego de los jugadores y las mascotas a las que alcanza.", null),
		new Objeto("maracas", "Maracas", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Suenan con cada clic. Agáchate para tocar un ritmo.", null).por(300),
		new Objeto("pandereta", "Pandereta", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Mira hacia abajo para golpear el parche y al frente para agitar las sonajas.", null).por(200),
		new Objeto("triangulo", "Triángulo", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Mira al frente para que el sonido se alargue y hacia abajo para que sea corto.", null).por(100),
		new Objeto("acordeon", "Acordeón", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Mira hacia arriba para tocar notas agudas. Agáchate para tocar un vals.", null),
		new Objeto("violin", "Violín", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 2, "Mantén el clic derecho para pasar el arco y mueve el ratón arriba y abajo para cambiar de nota.", null),
		new Objeto("saxofon", "Saxofón", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 2, "Mantén el clic derecho para soplar y mueve el ratón arriba y abajo para cambiar de nota.", null),
		new Objeto("keytar", "Teclado", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Un sintetizador con correa. Mira hacia arriba para tocar notas agudas.", null),
		new Objeto("piano", "Piano de cola", Rareza.CALVA, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Al usarlo se despliega delante de ti, con su banqueta. Toca notas y acordes con el teclado.", null).por(12000),
		new Objeto("electrica", "Guitarra eléctrica", Rareza.CALVA, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 3, "Cada clic es un acorde con distorsión. Agáchate para tocar un riff.", null),
		new Objeto("bocina", "Bocina del Campeón", Rareza.CALVA, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 20, "Solo la tiene quien ha ganado un torneo.", "Gana el torneo de los viernes."),
		new Objeto("farol", "Farolillo de verbena", Rareza.MELENA, Clase.ESPALDA, ItemUseAnimation.NONE, 0, "Un farolillo encendido que flota junto a tu hombro.", null),
		new Objeto("alas", "Alas de plumas", Rareza.CALVA, Clase.ESPALDA, ItemUseAnimation.NONE, 0, "Dos alas de colores a tu espalda. No sirven para volar.", null),
		new Objeto("buho", "Búho mensajero", Rareza.CALVA, Clase.ESPALDA, ItemUseAnimation.NONE, 0, "Te acompaña posado en el hombro.", null),
		new Objeto("pollo_goma", "Pollo de goma", Rareza.MECHON, Clase.JUGUETE, ItemUseAnimation.NONE, 8, "Grita cada vez que lo aprietas.", null),
		new Objeto("dado", "Dado gigante", Rareza.MECHON, Clase.JUGUETE, ItemUseAnimation.NONE, 20, "Saca un número del 1 al 6 que ven los jugadores cercanos.", null),
		new Objeto("bengala", "Bengala", Rareza.MECHON, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Echa chispas mientras la sostienes.", null),
		new Objeto("traca", "Traca", Rareza.MELENA, Clase.JUGUETE, ItemUseAnimation.NONE, 60, "Lanza tres cohetes. No hacen daño.", null),
		new Objeto("bola_cristal", "Bola de cristal", Rareza.MELENA, Clase.JUGUETE, ItemUseAnimation.NONE, 30, "Hazle una pregunta de sí o no y te contesta.", null),
		new Objeto("bola_nieve", "Bola de nieve de feria", Rareza.MELENA, Clase.JUGUETE, ItemUseAnimation.NONE, 60, "Agítala y nevará a tu alrededor durante unos segundos.", null),
		new Objeto("paraguas", "Paraguas", Rareza.MELENA, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Con él en la mano caes despacio. No funciona en combate.", null),
		new Objeto("lampara", "Lámpara maravillosa", Rareza.CALVA, Clase.JUGUETE, ItemUseAnimation.NONE, 40, "Frótala y saldrá un genio con muy mala leche.", null),
		// Los que salen de la mano. Todos con precio propio.
		new Objeto("avion", "Avión de papel", Rareza.MECHON, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Planea hacia donde miras y vuelve a tu mano.", null).por(100),
		new Objeto("cojin", "Cojín pedorro", Rareza.MECHON, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Déjalo en el suelo: suena cuando alguien lo pisa.", null).por(200),
		new Objeto("balon", "Balón de playa", Rareza.MECHON, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Cualquiera puede golpearlo.", null).por(300),
		new Objeto("caja_sorpresa", "Caja sorpresa", Rareza.MECHON, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Ábrela delante de alguien: salta un guante de boxeo. No hace daño.", null).por(1000),
		new Objeto("tarta_nata", "Tarta de nata", Rareza.MELENA, Clase.JUGUETE, ItemUseAnimation.NONE, 40, "Lánzasela a otro jugador: se le queda en la cara unos segundos.", null).por(2500),
		new Objeto("cometa_tiburon", "Cometa tiburón", Rareza.MELENA, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Vuela por encima de ti mientras sujetas el hilo.", null).por(2500),
		new Objeto("platillo", "Platillo volante", Rareza.CALVA, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Vuela hacia donde miras, con su rayo de luz.", null).por(8000),
		new Objeto("bola_disco", "Bola de discoteca", Rareza.CALVA, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Focos de colores, suelo de luces y música a tu alrededor.", null).por(8000),
		new Objeto("dragon_papel", "Dragón de papel", Rareza.CALVA, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Un dragón de diez bloques vuela sobre ti y escupe confeti.", null).por(8000),
		new Objeto("disfraz_dino", "Disfraz de dinosaurio", Rareza.CALVA, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Póntelo y sal a pasear: tus ojos asoman por el cuello.", null).por(12000),
		new Objeto("tiovivo", "Tiovivo", Rareza.CALVA, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Colócalo en el suelo: gira con música y caben cuatro jugadores.", null).por(12000),
		new Objeto("detonador", "Detonador", Rareza.CALVA, Clase.JUGUETE, ItemUseAnimation.NONE, 10, "Fuegos artificiales y tu nombre escrito en el cielo.", null).por(20000)
	);

	/** Una nota de una melodía: su semitono, o -1 si es un silencio, y los ticks que dura. */
	private record Paso(int nota, int dura) {
	}

	/** Melodías populares y clásicas, sin derechos, y las de los instrumentos de la tienda de música, compuestas para el servidor: parejas de semitono y duración. */
	private static final Map<String, List<List<Paso>>> MELODIAS = melodias(
		"trompeta", notaANota("trompeta"),
		"saxofon", notaANota("saxofon"),
		"violin", notaANota("violin"),
		"gaita", notaANota("gaita"),
		"piano", notaANota("piano"),
		"guitarra", List.of(
			// Cadencia andaluza.
			pasos(9, 5, 9, 3, 9, 4, 9, 8, 7, 5, 7, 3, 7, 4, 7, 8, 5, 5, 5, 3, 5, 4, 5, 8, 4, 5, 4, 3, 4, 4, 4, 16)
		),
		"tambor", List.of(
			pasos(0, 5, 12, 3, 12, 2, 12, 5, 0, 5, 12, 5, 0, 3, 0, 2, 12, 5, 24, 5, 0, 5, 12, 3, 12, 2, 12, 5, 0, 5, 12, 2, 12, 2, 12, 2, 12, 2, 0, 8)
		),
		"castanuelas", List.of(
			pasos(12, 4, 14, 2, 14, 2, 14, 4, 12, 4, 14, 4, 14, 4, 12, 4, 14, 2, 14, 2, 14, 4, 12, 4, 14, 4, 14, 4, 12, 2, 14, 2, 12, 2, 14, 2, 12, 8)
		),
		"electrica", List.of(
			pasos(9, 4, 9, 2, 9, 2, 12, 4, 9, 2, 14, 4, 9, 2, 16, 4, 14, 4, 12, 4, 9, 4, 9, 2, 9, 2, 7, 4, 9, 2, 4, 6, 7, 4, 9, 14)
		),
		"acordeon", List.of(
			pasos(4, 6, 16, 3, 14, 3, 16, 6, 9, 6, 12, 3, 11, 3, 12, 6, 7, 6, 14, 3, 12, 3, 11, 6, 4, 6, 12, 3, 11, 3, 9, 14)
		),
		"keytar", List.of(
			pasos(0, 2, 7, 2, 12, 2, 16, 2, 12, 2, 7, 2, 5, 2, 9, 2, 12, 2, 17, 2, 12, 2, 9, 2, 7, 2, 11, 2, 14, 2, 19, 2, 14, 2, 11, 2, 12, 4, 16, 4, 19, 4, 24, 10)
		),
		// En la percusión, menos de 12 es un golpe y lo demás, el otro.
		"maracas", List.of(
			pasos(0, 4, 12, 2, 12, 2, 0, 4, 12, 4, 0, 4, 12, 2, 12, 2, 0, 2, 0, 2, 12, 4, 0, 4, 12, 2, 12, 2, 0, 4, 12, 4, 0, 2, 12, 2, 0, 2, 12, 2, 0, 8)
		),
		"pandereta", List.of(
			pasos(0, 4, 12, 4, 12, 2, 12, 2, 0, 4, 12, 4, 0, 4, 12, 2, 12, 2, 0, 4, 12, 4, 0, 2, 0, 2, 12, 4, 0, 4, 12, 2, 12, 2, 12, 2, 12, 2, 0, 8)
		),
		"triangulo", List.of(
			pasos(12, 8, 0, 4, 0, 4, 12, 8, 0, 4, 0, 4, 12, 4, 0, 4, 12, 4, 0, 4, 12, 20)
		)
	);

	private static final class Tocando {
		final String que;
		final List<Paso> pasos;
		int van;
		int falta;
		/** Si es una muestra de la tienda: suena sin llevarlo en la mano, y solo para quien la ha pedido. */
		boolean muestra;
		/** En los que se tocan nota a nota, su melodía y el tic por el que va. */
		final Timbre.Melodia melodia;
		int tic;

		Tocando(String que, int cual) {
			this.que = que;
			this.pasos = MELODIAS.get(que).get(cual);
			this.melodia = Timbre.de(que) == null ? null : Timbre.de(que).melodias().get(cual);
		}
	}

	private static final Map<UUID, Tocando> TOCAN = new HashMap<>();
	/** Mientras suena la nota de una muestra: los demás no la oyen. */
	private static boolean muestra;
	/** Desde cuándo puede volver a usar cada uno lo que lleva en la mano. */
	private static final Map<UUID, Integer> ESPERAN = new HashMap<>();
	/** Cuántas melodías ha tocado cada uno, para alternarlas. */
	private static final Map<UUID, Integer> VUELTAS = new HashMap<>();
	/** Los animales que siguen a quien ha tocado el cencerro, y hasta cuándo. */
	private static final Map<UUID, Integer> LLAMAN = new HashMap<>();

	private Feria() {
	}

	@SuppressWarnings("unchecked")
	private static Map<String, List<List<Paso>>> melodias(Object... todas) {
		Map<String, List<List<Paso>>> m = new HashMap<>();
		for (int i = 0; i < todas.length; i += 2) {
			m.put((String) todas[i], (List<List<Paso>>) todas[i + 1]);
		}
		return Map.copyOf(m);
	}

	private static List<List<Paso>> notaANota(String clave) {
		return Timbre.de(clave).melodias().stream().map(m -> pasos(m.pasos())).toList();
	}

	private static List<Paso> pasos(int... n) {
		List<Paso> l = new java.util.ArrayList<>();
		for (int i = 0; i < n.length; i += 2) {
			l.add(new Paso(n[i], n[i + 1]));
		}
		return List.copyOf(l);
	}

	public static void registrar() {
		UseItemCallback.EVENT.register((j, nivel, mano) -> usar(j, nivel, mano));
		Concierto.registrar();
		// Apuntando a un bloque o a alguien, también suena: si no, en la ciudad casi nunca se podría tocar.
		UseEntityCallback.EVENT.register((j, nivel, mano, e, golpe) -> e instanceof Player && !nivel.isClientSide() && de(j.getItemInHand(mano)) != null ? usar(j, nivel, mano) : InteractionResult.PASS);
	}

	static Objeto de(String clave) {
		return TODOS.stream().filter(o -> o.clave.equals(clave)).findFirst().orElse(null);
	}

	static Objeto de(ItemStack i) {
		CustomData d = i.isEmpty() ? null : i.get(DataComponents.CUSTOM_DATA);
		return d == null ? null : d.copyTag().getString(MARCA).map(Feria::de).orElse(null);
	}

	/** La clave del que tiene en la mano y es suyo, o vacía. */
	static String enMano(ServerPlayer j, InteractionHand mano) {
		ItemStack i = j.getItemInHand(mano);
		return suyo(j.getUUID(), i) ? de(i).clave : "";
	}

	/** Si es el suyo: el que se prueba en la tienda no cuenta. */
	static Predicate<ItemStack> es(Objeto o) {
		return i -> de(i) == o && !Prueba.es(i);
	}

	static boolean es(ItemStack i) {
		return de(i) != null && !Prueba.es(i);
	}

	/** Si es uno de estos y ya lleva encima o tiene en el baúl otro igual. */
	static boolean repetido(ServerPlayer j, ItemStack i) {
		return es(i) && Taller.loTiene(j, de(i));
	}

	static boolean suyo(UUID id, ItemStack i) {
		Objeto o = de(i);
		return o != null && !Prueba.es(i) && tiene(id, o);
	}

	static boolean tiene(UUID id, Objeto o) {
		return Parcelas.cuenta(id).feria.contains(o.clave);
	}

	static ItemStack objeto(Objeto o) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_NAME, Texto.de(o.rareza.color + o.nombre));
		// Con un nombre puesto a mano, el libro de recetas no lo gasta como si fuera papel.
		i.set(DataComponents.CUSTOM_NAME, Texto.de(o.rareza.color + o.nombre).withStyle(s -> s.withItalic(false)));
		i.set(DataComponents.ITEM_MODEL, Identifier.parse(o.modelo()));
		i.set(DataComponents.MAX_STACK_SIZE, 1);
		i.set(DataComponents.LORE, new ItemLore(List.of(Texto.de("&7" + o.que), Texto.de(o.clase == Clase.ESPALDA ? "&7Complemento para la espalda" : "&fClic derecho &7para " + (o.clase == Clase.INSTRUMENTO ? "tocar" : "usar")), Texto.de(o.rareza.color + o.rareza.nivel))));
		CustomData.update(DataComponents.CUSTOM_DATA, i, t -> t.putString(MARCA, o.clave));
		if (o.uso != ItemUseAnimation.NONE) {
			// Para que el brazo se lo lleve a la boca, como el cuerno. Dura una hora: nadie llega a consumirlo.
			i.set(DataComponents.CONSUMABLE, new Consumable(3600, o.uso, Holder.direct(SoundEvents.EMPTY), false, List.of()));
			if (Timbre.de(o.clave) != null) {
				Concierto.ligero(i);
			}
		}
		return i;
	}

	/** Lo apunta como suyo y se lo entrega. Los complementos no son objetos: se ponen solos la primera vez. */
	static void conseguir(ServerPlayer j, Objeto o) {
		Parcelas.cambiar(j.getUUID(), c -> {
			c.feria.add(o.clave);
			if (o.clase == Clase.ESPALDA) {
				c.espalda = o.clave;
			}
		});
		if (o.clase != Clase.ESPALDA) {
			Baul.entregar(j, objeto(o));
		} else {
			j.sendSystemMessage(Texto.aviso("&fYa lo llevas puesto. ").append(Texto.boton("&a[Cambiarlo]", "/taller objeto " + o.clave, "&7Complementos para la espalda")));
		}
	}

	/** El de quien gana el torneo, esté o no conectado. */
	static void campeon(UUID id) {
		Objeto o = de("bocina");
		if (tiene(id, o)) {
			return;
		}
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		if (j != null) {
			conseguir(j, o);
			j.sendSystemMessage(Texto.aviso("&fComo ganador del torneo, has conseguido la &6&l" + o.nombre + "&f. Está en tu inventario o en tu baúl."));
		} else {
			Parcelas.cambiar(id, c -> {
				c.feria.add(o.clave);
				c.avisos.add("&fComo ganador del torneo, has conseguido la &6&l" + o.nombre + "&f. Recógela en Musicalvos.");
			});
		}
	}

	public static void salir(ServerPlayer j) {
		UUID id = j.getUUID();
		TOCAN.remove(id);
		ESPERAN.remove(id);
		VUELTAS.remove(id);
		LLAMAN.remove(id);
		Juguetes.salir(id);
		Concierto.salir(j);
		Suelto.salir(id);
	}

	// --- Usarlos ------------------------------------------------------------------------------------------------

	/** Delante de un altavoz, un tocadiscos o un estante, el juego cree que se usa el bloque y no avisa de lo que se lleva en la mano. @return si ha tocado */
	static boolean tocaAnte(ServerPlayer j, BlockState bloque) {
		ItemStack lleva = j.getMainHandItem();
		Objeto o = de(lleva);
		if (o == null || o.clase != Clase.INSTRUMENTO || !(bloque.getBlock() instanceof NoteBlock || bloque.getBlock() instanceof JukeboxBlock || bloque.getBlock() instanceof ShelfBlock && Prueba.vale(j, lleva))) {
			return false;
		}
		usar(j, j.level(), InteractionHand.MAIN_HAND);
		return true;
	}

	/** Toca lo que lleva en la mano. @return si era ese instrumento */
	static boolean toca(ServerPlayer j, String clave) {
		Objeto o = de(j.getMainHandItem());
		if (o == null || !o.clave.equals(clave)) {
			return false;
		}
		usar(j, j.level(), InteractionHand.MAIN_HAND);
		return true;
	}

	private static InteractionResult usar(Player quien, Level mundo, InteractionHand mano) {
		if (!(quien instanceof ServerPlayer j) || !(mundo instanceof ServerLevel nivel)) {
			return InteractionResult.PASS;
		}
		Objeto o = de(j.getItemInHand(mano));
		if (o == null || o.clase == Clase.ESPALDA || !Sesion.iniciada(j) || j.isSpectator()) {
			return InteractionResult.PASS;
		}
		ItemStack lleva = j.getItemInHand(mano);
		if (Prueba.es(lleva) ? !Prueba.vale(j, lleva) : !tiene(j.getUUID(), o)) {
			j.sendSystemMessage(Texto.de("&cEs de otro jugador. &fConsigue el tuyo en " + (o.clase == Clase.INSTRUMENTO ? "Musicalvos" : "el Bazar")), true);
			return InteractionResult.FAIL;
		}
		int ahora = CalvosCraft.servidor().getTickCount();
		if (ESPERAN.getOrDefault(j.getUUID(), 0) > ahora) {
			return o.uso == ItemUseAnimation.NONE ? InteractionResult.FAIL : InteractionResult.PASS;
		}
		ESPERAN.put(j.getUUID(), ahora + o.espera);
		List<List<Paso>> suyas = MELODIAS.get(o.clave);
		boolean sonaba = TOCAN.remove(j.getUUID()) != null;
		if (suyas != null && j.isShiftKeyDown()) {
			if (!sonaba) {
				TOCAN.put(j.getUUID(), new Tocando(o.clave, VUELTAS.merge(j.getUUID(), 1, Integer::sum) % suyas.size()));
			}
		} else if (Timbre.de(o.clave) != null) {
			if (Concierto.usar(j, o)) {
				return InteractionResult.FAIL;
			}
		} else {
			hacer(nivel, j, o);
		}
		if (o.uso == ItemUseAnimation.NONE) {
			return InteractionResult.SUCCESS_SERVER;
		}
		return InteractionResult.PASS;
	}

	/** La nota de la escala según la altura a la que mira, y se lo dice. */
	static int nota(ServerPlayer j) {
		int n = altura(j, ESCALA.length);
		j.sendSystemMessage(Texto.de("&e♪ &f" + NOTAS[n % 7] + (n >= 14 ? " &7muy agudo" : n >= 7 ? " &7agudo" : " &7grave") + Prueba.queda(j)), true);
		return ESCALA[n];
	}

	/** De esas notas, cuál toca según la altura a la que mira. */
	static int altura(ServerPlayer j, int cuantas) {
		return Math.clamp(Math.round((VISTA - j.getXRot()) / (2 * VISTA) * (cuantas - 1)), 0, cuantas - 1);
	}

	/** Si lleva ese en la mano y es suyo, o lo está probando. */
	static boolean enMano(ServerPlayer j, String clave) {
		ItemStack i = j.getItemInHand(manoCon(j, clave));
		Objeto o = de(i);
		return o != null && o.clave.equals(clave) && !j.isSpectator() && (Prueba.es(i) ? Prueba.vale(j, i) : tiene(j.getUUID(), o));
	}

	static InteractionHand manoCon(ServerPlayer j, String clave) {
		Objeto o = de(j.getMainHandItem());
		return o != null && o.clave.equals(clave) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
	}

	private static float tono(int semitono) {
		return (float) Math.pow(2, (semitono - 12) / 12.0);
	}

	static void sonar(ServerPlayer j, SoundEvent s, float volumen, float tono) {
		if (muestra) {
			j.connection.send(new ClientboundSoundPacket(Holder.direct(s), SoundSource.RECORDS, j.getX(), j.getEyeY(), j.getZ(), volumen * Prueba.volumen(j), tono, j.getRandom().nextLong()));
			return;
		}
		j.level().playSound(null, j.getX(), j.getEyeY(), j.getZ(), s, SoundSource.RECORDS, volumen * Prueba.volumen(j), tono);
	}

	/** Uno de los sonidos de herramientas/generar_sonidos.py. Quien juega sin los gráficos del servidor oye en su lugar el bloque de notas que más se le parece. */
	private static void propio(ServerPlayer j, String cual, int toma, float tono, SoundEvent parecido, float suTono) {
		float volumen = VOLUMEN * Prueba.volumen(j);
		Holder<SoundEvent> nuestro = Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "instrumento." + cual + "_" + toma))), otro = Holder.direct(parecido);
		long semilla = j.getRandom().nextLong();
		for (ServerPlayer q : muestra ? List.of(j) : ((ServerLevel) j.level()).players()) {
			if (q.distanceToSqr(j) < 256 * Math.max(1, volumen * volumen)) {
				boolean oye = PaqueteRecursos.tiene(q) || Bedrock.es(q);
				q.connection.send(new ClientboundSoundPacket(oye ? nuestro : otro, SoundSource.RECORDS, j.getX(), j.getEyeY(), j.getZ(), volumen, oye ? tono : suTono, semilla));
			}
		}
	}

	/** Las notas: dos tomas, a 6 y a 18 semitonos, para que cada una cambie poco de altura. */
	private static void nota(ServerPlayer j, String que, int n, SoundEvent parecido) {
		int toma = n >= 12 ? 1 : 0;
		propio(j, que, toma, tono(12 + n - (toma == 1 ? 18 : 6)), parecido, tono(n));
	}

	private static void tocar(ServerPlayer j, String que, int n) {
		if (n < 0) {
			return;
		}
		ServerLevel nivel = (ServerLevel) j.level();
		switch (que) {
			case "guitarra" -> {
				// La nota de abajo, la tercera y la quinta; menor en los grados que lo piden.
				int g = n % 12;
				sonar(j, SoundEvents.NOTE_BLOCK_GUITAR.value(), VOLUMEN, tono(n));
				sonar(j, SoundEvents.NOTE_BLOCK_GUITAR.value(), VOLUMEN * 0.7F, tono(Math.min(24, n + (g == 2 || g == 9 || g == 11 ? 3 : 4))));
				sonar(j, SoundEvents.NOTE_BLOCK_GUITAR.value(), VOLUMEN * 0.7F, tono(Math.min(24, n + 7)));
			}
			case "tambor" -> sonar(j, (n < 8 ? SoundEvents.NOTE_BLOCK_BASEDRUM : n < 18 ? SoundEvents.NOTE_BLOCK_SNARE : SoundEvents.NOTE_BLOCK_HAT).value(), VOLUMEN, n < 8 ? 0.8F : 1);
			case "castanuelas" -> {
				sonar(j, SoundEvents.NOTE_BLOCK_HAT.value(), VOLUMEN, 1.2F + (n - 12) * 0.08F);
				sonar(j, SoundEvents.WOOD_HIT, 0.5F, 1.9F);
			}
			case "electrica" -> nota(j, que, n, SoundEvents.NOTE_BLOCK_GUITAR.value());
			case "acordeon" -> nota(j, que, n, SoundEvents.NOTE_BLOCK_BIT.value());
			case "keytar" -> nota(j, que, n, SoundEvents.NOTE_BLOCK_PLING.value());
			case "maracas" -> propio(j, que, n < 12 ? 0 : 1, 0.96F + 0.08F * j.getRandom().nextFloat(), SoundEvents.NOTE_BLOCK_HAT.value(), n < 12 ? 1.6F : 1.9F);
			case "pandereta" -> propio(j, que, n < 12 ? 0 : 1, 0.97F + 0.06F * j.getRandom().nextFloat(), n < 12 ? SoundEvents.NOTE_BLOCK_SNARE.value() : SoundEvents.NOTE_BLOCK_CHIME.value(), n < 12 ? 1.4F : 2);
			// La toma larga es la primera.
			case "triangulo" -> propio(j, que, n < 12 ? 1 : 0, 1, SoundEvents.NOTE_BLOCK_BELL.value(), 2);
			default -> {
			}
		}
		if (muestra) {
			return;
		}
		Vec3 p = j.getEyePosition().add(Vec3.directionFromRotation(0, j.getYRot()).scale(0.7));
		// Con la cantidad a cero, el primer número es el color de la nota.
		nivel.sendParticles(ParticleTypes.NOTE, p.x, p.y + 0.5, p.z, 0, n / 24.0, 0, 0, 1);
	}

	private static void hacer(ServerLevel nivel, ServerPlayer j, Objeto o) {
		Vec3 ojos = j.getEyePosition(), mira = j.getLookAngle();
		switch (o.clave) {
			case "guitarra", "castanuelas" -> tocar(j, o.clave, o.clave.equals("castanuelas") ? 12 + nivel.getRandom().nextInt(3) : nota(j));
			case "electrica", "acordeon", "keytar" -> tocar(j, o.clave, nota(j));
			case "maracas" -> tocar(j, o.clave, nivel.getRandom().nextInt(2) * 12);
			case "pandereta", "triangulo" -> tocar(j, o.clave, j.getXRot() > 30 ? 0 : 12);
			case "tambor" -> tocar(j, o.clave, j.getXRot() > 30 ? 0 : j.getXRot() < -10 ? 24 : 12);
			case "cencerro" -> {
				sonar(j, SoundEvents.NOTE_BLOCK_COW_BELL.value(), VOLUMEN, 0.8F);
				if (Prueba.activa(j)) {
					return;
				}
				LLAMAN.put(j.getUUID(), CalvosCraft.servidor().getTickCount() + 160);
			}
			case "silbato" -> {
				sonar(j, SoundEvents.NOTE_BLOCK_FLUTE.value(), VOLUMEN, 1.9F);
				sonar(j, SoundEvents.NOTE_BLOCK_BIT.value(), 0.3F, 2);
				if (!Prueba.activa(j)) {
					llamar(nivel, j);
				}
			}
			case "bocina" -> {
				sonar(j, SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 2, 1.6F);
				sonar(j, SoundEvents.NOTE_BLOCK_TRUMPET.value(), 2, 0.6F);
				sonar(j, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(0).value(), 0.35F, 1.6F);
				Armas.confeti(nivel, ojos.add(mira.scale(1.5)), 10, 0.3);
			}
			case "matasuegras" -> {
				sonar(j, SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 1, 1.8F);
				sonar(j, SoundEvents.NOTE_BLOCK_BIT.value(), 0.5F, 0.9F);
			}
			case "confeti" -> {
				sonar(j, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.9F, 1.4F);
				sonar(j, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.7F, 1.2F);
				for (int k = 1; k <= 5; k++) {
					Vec3 p = ojos.add(mira.scale(k * 0.9)).add(0, -0.15, 0);
					Armas.confeti(nivel, p, 15 + 5 * k, 0.09 * k);
				}
				Vec3 p = ojos.add(mira.scale(3));
				nivel.sendParticles(ParticleTypes.FIREWORK, p.x, p.y, p.z, 14, 0.3, 0.3, 0.3, 0.08);
			}
			case "pompero" -> {
				sonar(j, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 0.5F, 1.6F);
				Vec3 p = ojos.add(mira.scale(1.1));
				Pompas.soplar(nivel, j, p, mira);
			}
			case "pistola" -> disparar(nivel, j, ojos, mira);
			case "pollo_goma", "dado", "bengala", "traca", "bola_cristal", "bola_nieve", "paraguas", "lampara" -> Juguetes.usar(nivel, j, o.clave);
			default -> {
				if (o.suelto()) {
					Suelto.usar(j, o);
				}
			}
		}
	}

	private static void disparar(ServerLevel nivel, ServerPlayer j, Vec3 ojos, Vec3 mira) {
		sonar(j, SoundEvents.PLAYER_SPLASH, 0.25F, 1.8F);
		Vec3 fin = nivel.clip(new ClipContext(ojos, ojos.add(mira.scale(9)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, j)).getLocation();
		double largo = fin.distanceTo(ojos);
		LivingEntity toca = nivel.getEntitiesOfClass(LivingEntity.class, new AABB(ojos, fin).inflate(0.6), e -> e != j && e.isAlive() && !e.isSpectator() && e.getBoundingBox().inflate(0.3).clip(ojos, fin).isPresent()).stream()
			.min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(ojos))).orElse(null);
		if (toca != null) {
			largo = Math.min(largo, toca.getEyePosition().distanceTo(ojos));
			// Solo ayuda: a las criaturas no les hace nada.
			if (toca.isOnFire() && (toca instanceof Player || toca instanceof TamableAnimal)) {
				toca.clearFire();
				sonar(j, SoundEvents.FIRE_EXTINGUISH, 0.6F, 1.2F);
			}
		}
		for (double d = 1; d < largo; d += 0.35) {
			Vec3 p = ojos.add(mira.scale(d)).add(0, -0.2 - 0.006 * d * d, 0);
			nivel.sendParticles(ParticleTypes.FALLING_WATER, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0);
		}
		Vec3 p = ojos.add(mira.scale(largo));
		nivel.sendParticles(ParticleTypes.SPLASH, p.x, p.y, p.z, 14, 0.2, 0.2, 0.2, 0.1);
	}

	/** Las mascotas en pie que están a menos de 48 bloques. */
	private static void llamar(ServerLevel nivel, ServerPlayer j) {
		int n = 0;
		for (TamableAnimal m : nivel.getEntitiesOfClass(TamableAnimal.class, j.getBoundingBox().inflate(48), x -> x.isOwnedBy(j) && !x.isOrderedToSit() && !x.isPassenger() && !x.isLeashed())) {
			m.tryToTeleportToOwner();
			n++;
		}
		j.sendSystemMessage(Texto.de(n == 0 ? "&7No hay mascotas tuyas en pie cerca" : n == 1 ? "&aTu mascota acude a tu lado" : "&aTus " + n + " mascotas acuden a tu lado"), true);
	}

	/** Si en la tienda se puede escuchar. */
	static boolean suena(Objeto o) {
		return MELODIAS.containsKey(o.clave) || Set.of("cencerro", "silbato", "bocina", "matasuegras").contains(o.clave);
	}

	/** Una muestra, que solo oye quien la pide: su melodía, o cómo suena una vez. */
	static void oir(ServerPlayer j, Objeto o) {
		List<List<Paso>> suyas = MELODIAS.get(o.clave);
		if (suyas != null) {
			Tocando t = new Tocando(o.clave, 0);
			t.muestra = true;
			TOCAN.put(j.getUUID(), t);
			return;
		}
		muestra = true;
		switch (o.clave) {
			case "cencerro" -> sonar(j, SoundEvents.NOTE_BLOCK_COW_BELL.value(), VOLUMEN, 0.8F);
			case "silbato" -> sonar(j, SoundEvents.NOTE_BLOCK_FLUTE.value(), VOLUMEN, 1.9F);
			case "bocina" -> sonar(j, SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 2, 1.6F);
			default -> sonar(j, SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 1, 1.8F);
		}
		muestra = false;
	}

	public static void tick(MinecraftServer s) {
		Pompas.tick();
		Juguetes.tick(s);
		Concierto.tick(s);
		Suelto.tick(s);
		int ahora = s.getTickCount();
		TOCAN.entrySet().removeIf(x -> {
			ServerPlayer j = s.getPlayerList().getPlayer(x.getKey());
			Tocando t = x.getValue();
			if (j == null || !j.isAlive() || !t.muestra && de(j.getMainHandItem()) != de(t.que) && de(j.getOffhandItem()) != de(t.que)) {
				return true;
			}
			if (t.melodia != null) {
				return Concierto.sola(j, t.que, t.melodia, t.tic++, t.muestra);
			}
			if (t.falta-- > 0) {
				return false;
			}
			Paso p = t.pasos.get(t.van++);
			t.falta = p.dura - 1;
			muestra = t.muestra;
			tocar(j, t.que, p.nota);
			muestra = false;
			return t.van >= t.pasos.size();
		});
		if (ahora % 10 != 0) {
			return;
		}
		LLAMAN.entrySet().removeIf(x -> {
			ServerPlayer j = s.getPlayerList().getPlayer(x.getKey());
			if (j == null || x.getValue() < ahora) {
				return true;
			}
			// En la ciudad los animales no salen de la parcela en la que están.
			if (!Proteccion.guardada(j)) {
				j.level().getEntitiesOfClass(Animal.class, j.getBoundingBox().inflate(16), a -> !(a instanceof TamableAnimal) && !a.isLeashed() && !a.isPassenger() && a.distanceToSqr(j) > 9 && !Proteccion.guardada(a))
					.forEach(a -> a.getNavigation().moveTo(j, 1.2));
			}
			return false;
		});
	}
}
