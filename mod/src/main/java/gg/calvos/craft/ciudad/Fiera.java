package gg.calvos.craft.ciudad;

import java.util.Arrays;
import java.util.Locale;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** La figura de una criatura gigante de la noche de caza, que es una {@link Criatura}. La de verdad, invisible, es {@link gg.calvos.craft.juego.Presa}. */
public final class Fiera {
	public enum Especie {
		ARANA("La Tejedora", "tejedora", 0xF2B43A, Items.SPIDER_EYE, 2.6F, 2.6F, 1.4F, -2.3F),
		JABALI("El Cerril", "jabali", 0xE0785A, Items.PORKCHOP, 2.4F, 2.9F, 0.8F, 2.8F),
		TORTUGA("El Peñasco", "penasco", 0x6FD6E0, Items.TURTLE_SCUTE, 2.2F, 2.2F, 0.7F, 3.0F);

		/** Lo que mide un devastador, que es quien le presta el cuerpo. */
		private static final float ANCHO = 1.95F, ALTO = 2.2F;
		public final String nombre;
		/** Los de su trofeo en «Mi colección». */
		public final int color;
		public final Item icono;
		public final String clave = this.name().toLowerCase(Locale.ROOT);
		/** La de {@link Criatura}, que es también su nombre en el paquete de Bedrock. */
		public final String figura;
		/** De su {@link Bulto}: lo que mide, a qué altura empieza y cuánto sale del centro; hacia atrás, en negativo. */
		private final float grueso, largo, alza, sale;

		Especie(String nombre, String figura, int color, Item icono, float grueso, float largo, float alza, float sale) {
			this.nombre = nombre;
			this.figura = figura;
			this.color = color;
			this.icono = icono;
			this.grueso = grueso;
			this.largo = largo;
			this.alza = alza;
			this.sale = sale;
		}

		/** «Tejedora» */
		public String apodo() {
			return this.nombre.substring(3);
		}

		/** Su nombre dentro de una frase: «la Tejedora» o «al Cerril». @param tras la preposición de delante, «a» o «de», o nada */
		public String en(String tras) {
			boolean ella = this.nombre.startsWith("La ");
			return (tras.isEmpty() ? ella ? "la " : "el " : ella ? tras + " la " : tras + "l ") + this.apodo();
		}

		/** Lo que hay que ampliar ese cuerpo. */
		public float tamano() {
			return this.ancho() / ANCHO;
		}

		public float ancho() {
			return Esqueleto.de(this.figura).ancho;
		}

		public float alto() {
			return ALTO * this.tamano();
		}

		public static Especie de(String figura) {
			return Arrays.stream(values()).filter(e -> e.figura.equals(figura)).findFirst().orElseThrow();
		}
	}

	/** Lo que sabe hacer alguna de ellas. Sus nombres son los de herramientas/criaturas/. */
	public enum Gesto {
		NADA(null), PREPARA("prepara"), ATACA("muerde"), MAREO("mareo"), MUERE("muere"), RUGE("ruge"),
		SALTA("salta"), CAE("cae"), TEJE("teje"),
		EMBISTE("embiste"),
		PISOTON("pisoton"), LANZA("lanza"), ESCONDE("esconde"), ESCONDIDA("escondida"), GIRA("gira"), SALE("sale");

		private final String nombre;

		Gesto(String nombre) {
			this.nombre = nombre;
		}

		/** Si tiene la cabeza metida en el caparazón. */
		private boolean metida() {
			return this == ESCONDE || this == ESCONDIDA || this == GIRA;
		}
	}

	/** Lo que más sale del cuerpo que le presta el devastador: la cabeza o, en la araña, el vientre. Lo que le den ahí también le duele. */
	public static final class Bulto extends Adorno.Zona {
		public final LivingEntity de;
		private final Especie cual;

		private Bulto(ServerLevel nivel, Especie cual, LivingEntity de) {
			super(nivel, cual.grueso, cual.largo, "cc_fiera", j -> true);
			this.cual = cual;
			this.de = de;
			this.seguir(false);
		}

		private void seguir(boolean metida) {
			double a = Math.toRadians(this.de.yBodyRot), sale = metida ? 0 : this.cual.sale;
			this.setPos(this.de.getX() - Math.sin(a) * sale, this.de.getY() + this.cual.alza, this.de.getZ() + Math.cos(a) * sale);
		}
	}

	private final Criatura criatura;
	private final Bulto bulto;
	private Gesto gesto = Gesto.NADA;

	public Fiera(ServerLevel nivel, Especie cual, LivingEntity de) {
		// Es de fuera: de noche se ve como lo demás.
		this.criatura = new Criatura(nivel, cual.figura, de).lejos(5).sinFarola();
		this.bulto = new Bulto(nivel, cual, de);
		Vida.pasajera(nivel, this.bulto);
	}

	public boolean es(Entity e) {
		return this.criatura.es(e);
	}

	public void gesto(Gesto g) {
		if (g != this.gesto) {
			this.gesto = g;
			this.criatura.gesto(g.nombre, 1);
		}
	}

	public Gesto gesto() {
		return this.gesto;
	}

	/** Le han dado. */
	public void encajar() {
		this.criatura.encajar();
	}

	/** Lo sigue con la cabeza. @param a o nulo, a nadie */
	public void mirar(Entity a) {
		this.criatura.mirar(a);
	}

	/** Una vez por tic. */
	public void tick(LivingEntity de) {
		this.criatura.llevar(de.getX(), de.getY(), de.getZ(), de.yBodyRot);
		this.criatura.tick();
		this.bulto.seguir(this.gesto.metida());
	}

	public void quitar() {
		this.criatura.quitar();
		this.bulto.discard();
	}
}
