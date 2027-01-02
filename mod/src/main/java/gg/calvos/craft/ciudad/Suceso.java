package gg.calvos.craft.ciudad;

import java.util.List;

/**
 * Algo que hace un jugador y que los vecinos que lo ven comentan con el cuerpo; uno de ellos, a veces, también con una frase ({@link Comentario}). Quién reacciona, cuándo y con cuál de estos gestos lo reparte {@link Sucesos}:
 * no hay dos seguidos iguales ni dos vecinos que hagan lo mismo a la vez, mientras queden gestos.
 */
public enum Suceso {
	/** Un cojín pedorro: unos se tapan la nariz y se alejan, otros se ríen. */
	PEDO(7, 6, 12, 15, 0, "nariz risa nariz disimula", "nariz palma nariz niega disimula"),
	/** Pompas de jabón: las siguen con la mirada y las explotan con el dedo. */
	POMPAS(7, 4, 8, 7, 6, "pincha mira pincha salta risa", "pincha mira asiente pincha"),
	/** El pollo de goma y su chillido. */
	POLLO(8, 4, 10, 12, 2, "risa salta imita risa", "oidos palma niega risa"),
	/** A otro le han mojado o le han dado un tartazo. */
	BURLA(8, 3, 8, 10, 8, "risa aplaude risa disimula", "palma risa disimula niega"),
	/** Algo vuela: una cometa, un avión de papel, un platillo. */
	VUELA(14, 4, 14, 20, 10, "mira aplaude mira salta", "mira asiente mira encoge"),
	/** Fuegos en el cielo. */
	FUEGOS(26, 8, 4, 4, 16, "mira celebra aplaude mira salta", "mira oidos aplaude asiente"),
	/** Alguien baja la palanca de un detonador. */
	PELIGRO(16, 8, 10, 2, 0, "cubre oidos susto cubre", "cubre oidos disimula manos"),
	/** Una bola de discoteca o un tiovivo. */
	BAILE(12, 8, 6, 5, 6, "baila menea palmas celebra", "compas palmas asiente compas"),
	/** Un susto de mentira: una caja sorpresa o un dinosaurio en plena calle. */
	SUSTO(9, 5, 14, 20, 0, "susto risa manos salta risa", "susto cubre niega palma"),
	/** Una gracia: confeti, pompas, un pollo de goma. */
	GRACIA(8, 3, 20, 25, 4, "risa aplaude salta pulgar", "asiente palma encoge disimula"),
	/** Un ruido fuerte y de golpe. */
	RUIDO(9, 4, 20, 25, 0, "susto oidos risa", "oidos enfado niega"),
	/** Se cae de un buen sitio. */
	CAIDA(14, 5, 12, 12, 4, "risa disimula palma risa aplaude", "disimula palma susto niega"),
	/** Lleva algo puesto que no se le había visto. */
	ESTRENO(8, 4, 45, 60, 10, "pulgar aplaude beso pulgar celebra", "pulgar asiente encoge asiente"),
	PREMIO(9, 3, 10, 8, 0, "aplaude celebra pulgar", "aplaude asiente pulgar"),
	/** Un premio de los grandes. */
	GORDO(18, 12, 4, 4, 0, "celebra salta aplaude palmas", "aplaude palmas reverencia celebra"),
	PIERDE(5, 1, 40, 40, 0, "animo pena encoge animo", "encoge animo palma lamenta");

	/** Desde dónde se ve y cuántos reaccionan como mucho. */
	final double radio;
	final int cuantos;
	/** En tics: lo que tiene que pasar para que vuelva a contar en el mismo jugador, lo que descansa cada vecino y lo que tardan en darse cuenta. */
	final int descanso, respiro, tarda;
	final List<String> alegres, serios;

	Suceso(double radio, int cuantos, int descanso, int respiro, int tarda, String alegres, String serios) {
		this.radio = radio;
		this.cuantos = cuantos;
		this.descanso = descanso * 20;
		this.respiro = respiro * 20;
		this.tarda = tarda;
		this.alegres = List.of(alegres.split(" "));
		this.serios = List.of(serios.split(" "));
	}
}
