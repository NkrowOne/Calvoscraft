package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Repertorio.Ficha;

/** El título de lo que se va a tocar, en grande, al elegirlo y al empezar. Debajo, quién lo escribió y, después, lo que conviene saber en cada momento. Es igual para todos los instrumentos. */
final class Rotulo {
	private float titulo, pista;
	private String dicho = "";

	/** @param dice la indicación de ahora, o nada; @param urge si va por delante de quién la escribió; @param tapa si hay algo encima y no debe verse nada */
	void dibuja(Pintor p, String dice, boolean urge, boolean tapa, float cx, float base, float dt) {
		Ficha f = Solista.ficha();
		dice = Solista.presenta() && !urge ? f.autor() : dice;
		this.dibuja(p, f.titulo(), !tapa && Solista.enGrande(), tapa ? "" : dice, cx, base, dt);
	}

	void dibuja(Pintor p, String nombre, boolean grande, String dice, float cx, float base, float dt) {
		this.titulo += ((grande ? 1 : 0) - this.titulo) * Math.min(1, dt * (grande ? 11 : 6));
		boolean cambia = !dice.equals(this.dicho);
		this.pista += ((dice.isEmpty() || cambia ? 0 : 1) - this.pista) * Math.min(1, dt * (cambia ? 14 : 8));
		if (cambia && (this.pista < .06F || this.dicho.isEmpty())) {
			this.dicho = dice;
		}
		Luces.rotulo(p, nombre, this.titulo, this.dicho, this.pista, cx, base);
	}
}
