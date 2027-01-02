package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Sucesos;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.juego.Premios.Rareza;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.entity.Entity;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Los instrumentos y los objetos de feria: se llevan en la mano y se usan con clic derecho. En los instrumentos, la altura a la que se mira es la nota, y agachado suena una melodía.
 * Son de quien los ha conseguido: otro jugador no puede usarlos, y su dueño no los pierde (ver {@link Propio}). Los modelos salen de herramientas/generar_armas.py.
 */
public final class Feria {
	private static final String MARCA = "calvoscraft_feria";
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

	/** Los que se lanzan, se dejan en el suelo o se agitan: el brazo acompaña. Con los demás no se mueve, que en Bedrock parecía un golpe. */
	private static final Set<String> CON_EL_BRAZO = Set.of("avion", "cojin", "balon", "tarta_nata", "dado", "bola_nieve", "tiovivo", "traca", "platillo", "cometa_tiburon");
	private static final Set<String> SUELTOS = Set.of("avion", "cojin", "balon", "caja_sorpresa", "tarta_nata", "cometa_tiburon", "platillo", "bola_disco", "dragon_papel", "disfraz_dino", "tiovivo", "detonador");

	static final List<Objeto> TODOS = List.of(
		new Objeto("trompeta", "Trompeta", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 2, "Mantén el clic derecho y mueve el ratón arriba y abajo para cambiar de nota.", null),
		new Objeto("castanuelas", "Castañuelas", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Mantén el clic derecho y mueve el ratón arriba y abajo. Con la mano quieta, los dedos redoblan.", null),
		new Objeto("cencerro", "Cencerro", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Mantén el clic derecho y agítalo con el ratón. Los animales cercanos te siguen durante unos segundos.", null),
		new Objeto("silbato", "Silbato", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 2, "Pita mientras mantienes el clic derecho. Tus mascotas cercanas acuden a tu lado, salvo las que están sentadas.", null),
		new Objeto("matasuegras", "Matasuegras", Rareza.MECHON, Clase.JUGUETE, ItemUseAnimation.TOOT_HORN, 14, "Se desenrolla al soplar.", null),
		new Objeto("pompero", "Pompero", Rareza.MECHON, Clase.JUGUETE, ItemUseAnimation.TOOT_HORN, 8, "Sopla y salen pompas de jabón.", null),
		new Objeto("tambor", "Tambor", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Mantén el clic derecho y mueve el ratón arriba y abajo: cada movimiento es un golpe. Con la mano quieta, redobla.", null),
		new Objeto("guitarra", "Guitarra española", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.CROSSBOW, 2, "Mantén el clic derecho y mueve el ratón arriba y abajo para rasguear. Los números y la rueda cambian de acorde.", null),
		new Objeto("gaita", "Gaita", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 2, "Mantén el clic derecho y mueve el ratón arriba y abajo para cambiar de nota. El roncón la acompaña.", null),
		new Objeto("confeti", "Cañón de confeti", Rareza.MELENA, Clase.JUGUETE, ItemUseAnimation.NONE, 30, "Lanza confeti hacia donde miras.", null),
		new Objeto("pistola", "Pistola de agua", Rareza.MELENA, Clase.JUGUETE, ItemUseAnimation.NONE, 4, "Apaga el fuego de los jugadores y las mascotas a las que alcanza.", null),
		new Objeto("maracas", "Maracas", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Mantén el clic derecho y agítalas con el ratón arriba y abajo.", null).por(300),
		new Objeto("pandereta", "Pandereta", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Mantén el clic derecho y agítala con el ratón. Un clic sin moverlo es una palmada en el parche.", null).por(200),
		new Objeto("triangulo", "Triángulo", Rareza.MECHON, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Haz clic derecho para golpearlo y mantenlo pulsado para que siga sonando.", null).por(100),
		new Objeto("acordeon", "Acordeón", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Mantén el clic derecho y mueve el ratón arriba y abajo para cambiar de nota. La mano izquierda te acompaña al compás.", null),
		new Objeto("violin", "Violín", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 2, "Mantén el clic derecho para pasar el arco y mueve el ratón arriba y abajo para cambiar de nota.", null),
		new Objeto("saxofon", "Saxofón", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 2, "Mantén el clic derecho para soplar y mueve el ratón arriba y abajo para cambiar de nota.", null),
		new Objeto("keytar", "Teclado", Rareza.MELENA, Clase.INSTRUMENTO, ItemUseAnimation.CROSSBOW, 2, "Al usarlo salen sus teclas: toca con el teclado o con el ratón. Tiene cuatro sonidos: piano eléctrico, solista, órgano y cuerdas.", null),
		new Objeto("piano", "Piano de cola", Rareza.CALVA, Clase.INSTRUMENTO, ItemUseAnimation.NONE, 2, "Al usarlo se despliega delante de ti, con su banqueta. Toca notas y acordes con el teclado.", null).por(12000),
		new Objeto("electrica", "Guitarra eléctrica", Rareza.CALVA, Clase.INSTRUMENTO, ItemUseAnimation.CROSSBOW, 2, "Acordes con distorsión y solos: mantén el clic derecho y mueve el ratón arriba y abajo.", null),
		new Objeto("bocina", "Bocina del Campeón", Rareza.CALVA, Clase.INSTRUMENTO, ItemUseAnimation.TOOT_HORN, 2, "Mantén el clic derecho y mueve el ratón arriba y abajo para cambiar de nota. Solo la tiene quien ha ganado un torneo.", "Gana el torneo de los viernes."),
		new Objeto("farol", "Farolillo de verbena", Rareza.MELENA, Clase.ESPALDA, ItemUseAnimation.NONE, 0, "Un farolillo encendido que flota junto a tu hombro.", null),
		new Objeto("alas", "Alas de plumas", Rareza.CALVA, Clase.ESPALDA, ItemUseAnimation.NONE, 0, "Dos alas de colores a tu espalda. No sirven para volar.", null),
		new Objeto("buho", "Búho mensajero", Rareza.CALVA, Clase.ESPALDA, ItemUseAnimation.NONE, 0, "Te acompaña posado en el hombro.", null),
		new Objeto("manto", "Manto real", Rareza.CALVA, Clase.ESPALDA, ItemUseAnimation.NONE, 0, "El manto del Rey Creeper, a tu espalda. No protege.", Botin.COMO),
		new Objeto("mechita", "Mechita", Rareza.CALVA, Clase.ESPALDA, ItemUseAnimation.NONE, 0, "Una creeper pequeña, con corona, sentada en tu hombro. No explota.", Botin.COMO),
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

	private static final class Tocando {
		final String que;
		/** Si es una muestra de la tienda, de quién sale: suena sin llevarlo en la mano, y solo para quien la ha pedido. Si no, null. */
		final Entity muestra;
		/** Si la ventana desde la que se pidió ha llegado a estar abierta. */
		boolean ventana;
		/** Su melodía o, en una guitarra, su pieza, o en la percusión, su ritmo; y el tic por el que va. */
		final Timbre.Melodia melodia;
		final Cuerdas.Pieza pieza;
		final Compas.Ritmo ritmo;
		int tic;
		/** El tic en el que se corta, si es una muestra. */
		final int corte;

		Tocando(String que, int cual, Entity muestra) {
			this.que = que;
			this.muestra = muestra;
			this.pieza = Cuerdas.de(que) == null ? null : Cuerdas.de(que).piezas().get(cual);
			this.ritmo = Compas.de(que) == null ? null : Compas.de(que).get(cual);
			this.melodia = this.pieza != null || this.ritmo != null || Timbre.de(que) == null ? null : Timbre.de(que).melodias().get(cual);
			if (this.pieza != null) {
				List<Cuerdas.Paso> l = this.pieza.pasos();
				this.corte = corte(l.size(), i -> l.get(i).dura(), i -> Arrays.equals(l.get(i).trastes(), l.getFirst().trastes()));
			} else if (this.ritmo != null) {
				List<Compas.Golpe> l = this.ritmo.golpes();
				this.corte = corte(l.size(), i -> l.get(i).dura(), i -> l.get(i).fuerte());
			} else {
				int[] l = this.melodia == null ? new int[0] : this.melodia.pasos();
				this.corte = corte(l.length / 2, i -> l[2 * i + 1], i -> l[2 * i] == l[0]);
			}
		}

		/** Si la muestra ya ha sonado bastante, se ha cerrado la ventana desde la que se pidió o quien la pidió se ha alejado. */
		boolean sobra(ServerPlayer j) {
			boolean abierta = Formularios.ocupado(j);
			this.ventana |= abierta;
			return this.tic >= this.corte || this.ventana && !abierta || !cerca(j, this.muestra);
		}

		/**
		 * Dónde se corta una muestra: al acabar la nota más larga de ese rato, que suele cerrar una frase. Una pieza más corta suena entera.
		 * @param cierra si con esa nota parece acabada: es la misma con la que empieza o, en la percusión, un golpe fuerte
		 */
		private static int corte(int notas, IntUnaryOperator dura, IntPredicate cierra) {
			int t = 0, larga = 0, corte = MUESTRA;
			boolean cerrada = false;
			for (int i = 0; i < notas; i++) {
				int d = dura.applyAsInt(i);
				t += d;
				if (t > MUESTRA) {
					return corte;
				}
				if (t >= MUESTRA * 3 / 5 && (d > larga || d == larga && (cierra.test(i) || !cerrada))) {
					larga = d;
					corte = t;
					cerrada = cierra.test(i);
				}
			}
			return t;
		}
	}

	private static final Map<UUID, Tocando> TOCAN = new HashMap<>();
	/** Lo que dura como mucho una muestra, en tics, y hasta dónde llega. */
	private static final int MUESTRA = 200, LEJOS = 12;
	/** Mientras suena la muestra de un juguete, de quién sale: los demás no la oyen. */
	private static Entity muestra;
	/** Desde cuándo puede volver a usar cada uno lo que lleva en la mano. */
	private static final Map<UUID, Integer> ESPERAN = new HashMap<>();
	/** Cuántas melodías ha tocado cada uno, para alternarlas. */
	private static final Map<UUID, Integer> VUELTAS = new HashMap<>();
	/** Los animales que siguen a quien ha tocado el cencerro, y hasta cuándo. */
	private static final Map<UUID, Integer> LLAMAN = new HashMap<>();
	/** Desde cuándo puede volver a pasar lo que pasa al tocar algunos: mientras suena una nota tras otra, no se repite. */
	private static final Map<UUID, Integer> PASAN = new HashMap<>();
	/** Detrás de todos los que atienden un bloque. */
	private static final Identifier AL_FINAL = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "feria");

	private Feria() {
	}

	/** Cuántas piezas sabe tocar solo ese instrumento, o cero si no es de los de {@link Concierto}. */
	private static int piezas(String clave) {
		return Cuerdas.de(clave) != null ? Cuerdas.de(clave).piezas().size() : Compas.de(clave) != null ? Compas.de(clave).size() : Timbre.de(clave) != null ? Timbre.de(clave).melodias().size() : 0;
	}

	public static void registrar() {
		UseItemCallback.EVENT.register((j, nivel, mano) -> usar(j, nivel, mano));
		Concierto.registrar();
		Concierto.alTocar(Feria::efecto);
		// Apuntando a un bloque o a alguien, también suena: si no, en la ciudad casi nunca se podría tocar.
		UseEntityCallback.EVENT.register((j, nivel, mano, e, golpe) -> e instanceof Player && !nivel.isClientSide() && de(j.getItemInHand(mano)) != null ? usar(j, nivel, mano) : InteractionResult.PASS);
		UseBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, AL_FINAL);
		UseBlockCallback.EVENT.register(AL_FINAL, (j, nivel, mano, golpe) -> j instanceof ServerPlayer sp && sinAviso(sp, mano) ? sobre(sp, mano, golpe) : InteractionResult.PASS);
	}

	static Objeto de(String clave) {
		return TODOS.stream().filter(o -> o.clave.equals(clave)).findFirst().orElse(null);
	}

	/** Las que van a la espalda de quien las lleva consigo sin tocarlas: ver {@link Espalda}. */
	static final Set<String> GUITARRAS = Set.of("guitarra", "electrica");

	/** La clave, si es una guitarra, o null. Se mira cada poco en todo el inventario: por eso no lee su ficha. */
	static String guitarra(ItemStack i) {
		Identifier m = i.is(Items.PAPER) ? i.get(DataComponents.ITEM_MODEL) : null;
		String k = m == null || !m.getPath().startsWith("arma/") ? "" : m.getPath().substring("arma/".length());
		return GUITARRAS.contains(k) ? k : null;
	}

	/** La primera que lleva en el inventario, o null. */
	static String guitarra(ServerPlayer j) {
		return j.getInventory().getNonEquipmentItems().stream().map(Feria::guitarra).filter(Objects::nonNull).findFirst().orElse(null);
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
		if (o.uso != ItemUseAnimation.NONE || Timbre.de(o.clave) != null && Timbre.de(o.clave).manera() != Timbre.Manera.TECLAS) {
			// Para que el brazo se lo lleve a la boca, como el cuerno, y en los que se tocan sin soplar, para que se sepa que los está tocando. Dura una hora: nadie llega a consumirlo.
			i.set(DataComponents.CONSUMABLE, new Consumable(3600, o.uso, Holder.direct(SoundEvents.EMPTY), false, List.of()));
			if (Timbre.de(o.clave) != null) {
				Concierto.ligero(i);
			}
		}
		return i;
	}

	/** El que se le da a alguien. En Bedrock cuenta cómo se usa allí: en los instrumentos lo dice ya el primer renglón. */
	static ItemStack objeto(Objeto o, ServerPlayer j) {
		ItemStack i = objeto(o);
		if (Bedrock.es(j)) {
			List<Component> dice = new ArrayList<>(i.get(DataComponents.LORE).lines());
			if (o.clase == Clase.INSTRUMENTO) {
				dice.remove(1);
				dice.set(0, Texto.de("&7" + Teclas.corto(j, Bedrock.tactil(o.que))));
			}
			dice.replaceAll(Bedrock::tactil);
			i.set(DataComponents.LORE, new ItemLore(dice));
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
			parar(j);
			Baul.entregar(j, objeto(o, j));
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
		PASAN.remove(id);
		Juguetes.salir(id);
		Teclas.salir(id);
		Concierto.salir(j);
		Suelto.salir(id);
		Curioseo.salir(id);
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

	/** Bedrock, cuando se toca un bloque, solo cuenta el bloque: de lo que se lleva en la mano no avisa. @return si lleva uno de estos */
	private static boolean sinAviso(ServerPlayer j, InteractionHand mano) {
		return mano == InteractionHand.MAIN_HAND && Bedrock.es(j) && de(j.getMainHandItem()) != null;
	}

	/** El toque en un bloque que no ha atendido nadie. Primero va lo que haga el bloque: una puerta se abre. */
	private static InteractionResult sobre(ServerPlayer j, InteractionHand mano, BlockHitResult golpe) {
		BlockState b = j.level().getBlockState(golpe.getBlockPos());
		InteractionResult r = j.isSecondaryUseActive() ? InteractionResult.PASS : b.useItemOn(j.getItemInHand(mano), j.level(), j, mano, golpe);
		if (r instanceof InteractionResult.TryEmptyHandInteraction) {
			r = b.useWithoutItem(j.level(), j, golpe);
		}
		return !r.consumesAction() && usaAnte(j, mano) ? InteractionResult.SUCCESS : r;
	}

	/** El toque en un bloque que no hace nada. @return si lo ha usado */
	static boolean usaAnte(ServerPlayer j, InteractionHand mano) {
		if (!sinAviso(j, mano)) {
			return false;
		}
		usar(j, j.level(), mano);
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

	/** Lo que se usa contra un vecino que pasea, en lugar de ponerse a hablar con él. */
	private static final Set<String> BROMAS = Set.of("pistola", "tarta_nata", "pompero");

	/** @return si lleva una broma en la mano y la ha gastado */
	static boolean broma(ServerPlayer j) {
		Objeto o = de(j.getMainHandItem());
		return o != null && BROMAS.contains(o.clave) && usar(j, j.level(), InteractionHand.MAIN_HAND) != InteractionResult.PASS;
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
		// Bedrock no cuenta cuándo lo suelta, y mientras lo tuviera en uso no llegaría ningún toque más.
		boolean sujeta = lleva.has(DataComponents.CONSUMABLE) && !Bedrock.es(j);
		if (ESPERAN.getOrDefault(j.getUUID(), 0) > ahora) {
			return sujeta ? InteractionResult.PASS : InteractionResult.FAIL;
		}
		ESPERAN.put(j.getUUID(), ahora + o.espera);
		int piezas = piezas(o.clave);
		boolean sonaba = TOCAN.remove(j.getUUID()) != null;
		if (piezas > 0 && j.isShiftKeyDown()) {
			if (!sonaba) {
				TOCAN.put(j.getUUID(), new Tocando(o.clave, VUELTAS.merge(j.getUUID(), 1, Integer::sum) % piezas, null));
			}
		} else if (Timbre.de(o.clave) != null) {
			if (Teclas.toca(j)) {
				return InteractionResult.FAIL;
			}
			Teclas.abrir(j, o.clave);
			if (Concierto.usar(j, o)) {
				return InteractionResult.FAIL;
			}
			if (!Prueba.es(lleva) && !Teclas.puestas(j)) { // En la prueba de la tienda cuentan los segundos, y con las teclas ya se toca nota a nota.
				Necesita.avisar(j, Necesita.Experiencia.INSTRUMENTOS);
			}
			if (Bedrock.es(j)) {
				return InteractionResult.FAIL;
			}
		} else {
			hacer(nivel, j, o);
		}
		return sujeta ? InteractionResult.PASS : CON_EL_BRAZO.contains(o.clave) ? InteractionResult.SUCCESS_SERVER : InteractionResult.CONSUME;
	}

	/** De tantas notas o acordes, cuál toca según la altura a la que mira. */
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

	static void sonar(ServerPlayer j, SoundEvent s, float volumen, float tono) {
		if (muestra != null) {
			j.connection.send(new ClientboundSoundPacket(Holder.direct(s), SoundSource.RECORDS, muestra.getX(), muestra.getEyeY(), muestra.getZ(), volumen * Prueba.volumen(j), tono, j.getRandom().nextLong()));
			return;
		}
		j.level().playSound(null, j.getX(), j.getEyeY(), j.getZ(), s, SoundSource.RECORDS, volumen * Prueba.volumen(j), tono);
	}

	private static void hacer(ServerLevel nivel, ServerPlayer j, Objeto o) {
		Vec3 ojos = j.getEyePosition(), mira = j.getLookAngle();
		if (!o.suelto()) {
			Curioseo.juguete(j, o.clave, ojos);
		}
		switch (o.clave) {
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

	/** Lo que pasa alrededor al tocar algunos. */
	private static void efecto(ServerPlayer j, String clave) {
		int ahora = CalvosCraft.servidor().getTickCount();
		boolean espera = PASAN.getOrDefault(j.getUUID(), 0) > ahora;
		switch (clave) {
			case "cencerro" -> {
				if (!Prueba.activa(j)) {
					LLAMAN.put(j.getUUID(), ahora + 160);
				}
			}
			case "silbato" -> {
				if (!espera && !Prueba.activa(j)) {
					PASAN.put(j.getUUID(), ahora + 30);
					llamar(j.level(), j);
				}
			}
			case "bocina" -> {
				// Solo al empezar y a unos pasos: mientras suena una melodía, taparía las notas.
				if (!espera) {
					Curioseo.juguete(j, clave, j.getEyePosition());
					Armas.confeti(j.level(), j.getEyePosition().add(j.getLookAngle().scale(3.5)).add(0, 1, 0), 10, 0.3);
				}
				PASAN.put(j.getUUID(), ahora + 60);
			}
			default -> {
			}
		}
	}

	private static void disparar(ServerLevel nivel, ServerPlayer j, Vec3 ojos, Vec3 mira) {
		sonar(j, SoundEvents.PLAYER_SPLASH, 0.25F, 1.8F);
		Vec3 fin = nivel.clip(new ClipContext(ojos, ojos.add(mira.scale(9)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, j)).getLocation();
		double largo = fin.distanceTo(ojos);
		Sucesos.mojar(j, ojos, fin);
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
		// Las salpicaduras no se ven en Bedrock; las gotas, sí (chorro(), en generar_bedrock.py).
		nivel.sendParticles(ParticleTypes.FALLING_WATER, p.x, p.y, p.z, 8, 0.15, 0.15, 0.15, 0);
	}

	/** Las mascotas en pie que están a menos de 48 bloques. */
	private static void llamar(ServerLevel nivel, ServerPlayer j) {
		int n = 0;
		for (TamableAnimal m : nivel.getEntitiesOfClass(TamableAnimal.class, j.getBoundingBox().inflate(48), x -> x.isOwnedBy(j) && !x.isOrderedToSit() && !x.isPassenger() && !x.isLeashed())) {
			m.tryToTeleportToOwner();
			n++;
		}
		// Quien toca un ritmo con el silbato no está llamando a nadie: si no acude ninguna, no se dice nada.
		if (n > 0) {
			j.sendSystemMessage(Texto.de(n == 1 ? "&aTu mascota acude a tu lado" : "&aTus " + n + " mascotas acuden a tu lado"), true);
		}
	}

	/** Si en la tienda se puede escuchar. */
	static boolean suena(Objeto o) {
		return piezas(o.clave) > 0 || o.clave.equals("matasuegras");
	}

	/** Una muestra, que solo oye quien la pide: un trozo de su melodía, o cómo suena una vez. Sale de quien atiende o, si se pide desde lejos, de uno mismo. */
	static void oir(ServerPlayer j, Objeto o, String atiende) {
		Entity figura = Vecinos.figura(j, atiende), de = figura != null && cerca(j, figura) ? figura : j;
		parar(j);
		if (piezas(o.clave) > 0) {
			TOCAN.put(j.getUUID(), new Tocando(o.clave, 0, de));
			return;
		}
		muestra = de;
		sonar(j, SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 1, 1.8F);
		muestra = null;
	}

	private static boolean cerca(ServerPlayer j, Entity e) {
		return !e.isRemoved() && e.level() == j.level() && e.distanceToSqr(j) < LEJOS * LEJOS;
	}

	/** La muestra se calla: ya lo tiene en la mano, o va a escuchar otra. */
	static void parar(ServerPlayer j) {
		if (TOCAN.remove(j.getUUID()) != null) {
			Concierto.parar(j);
		}
	}

	public static void tick(MinecraftServer s) {
		Pompas.tick();
		Curioseo.tick(s);
		Juguetes.tick(s);
		Teclas.tick(s);
		Concierto.tick(s);
		Suelto.tick(s);
		int ahora = s.getTickCount();
		TOCAN.entrySet().removeIf(x -> {
			ServerPlayer j = s.getPlayerList().getPlayer(x.getKey());
			Tocando t = x.getValue();
			if (j == null || !j.isAlive() || t.muestra == null && de(j.getMainHandItem()) != de(t.que) && de(j.getOffhandItem()) != de(t.que)) {
				return true;
			}
			if (t.muestra != null && t.sobra(j)) {
				Concierto.parar(j);
				return true;
			}
			if (t.melodia != null) {
				return Concierto.sola(j, t.que, t.melodia, t.tic++, t.muestra);
			}
			if (t.pieza != null) {
				return Concierto.sola(j, t.que, t.pieza, t.tic++, t.muestra);
			}
			return Concierto.sola(j, t.que, t.ritmo, t.tic++, t.muestra);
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
