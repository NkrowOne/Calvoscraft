package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Repertorio.Ficha;
import gg.calvos.craft.juego.Repertorio.Ritmo;

/** El título de lo que se va a tocar, en grande, al elegirlo y al empezar. Debajo, quién lo escribió y, después, lo que conviene saber en cada momento. Es igual para todos los instrumentos. */
final class Rotulo {
	private float titulo, pista;
	private String dicho = "";

	/** @param dice la indicación de ahora, o nada; @param urge si va por delante de quién la escribió; @param tapa si hay algo encima y no debe verse nada */
	void dibuja(Pintor p, String dice, boolean urge, boolean tapa, float cx, float base, float dt) {
		Ficha f = Solista.ficha();
		dice = Solista.firma() && !urge ? f.autor() : dice;
		this.dibuja(p, f.titulo(), Solista.ritmo(), !tapa && Solista.enGrande(), tapa ? "" : dice, cx, base, dt);
	}

	/** @param ritmo la etiqueta que va al lado del título, o null */
	void dibuja(Pintor p, String nombre, Ritmo ritmo, boolean grande, String dice, float cx, float base, float dt) {
		if (Repaso.seVa()) {
			grande = false;
			dice = "";
		}
		this.titulo += ((grande ? 1 : 0) - this.titulo) * Math.min(1, dt * (grande ? 11 : 6));
		boolean cambia = !dice.equals(this.dicho);
		this.pista += ((dice.isEmpty() || cambia ? 0 : 1) - this.pista) * Math.min(1, dt * (cambia ? 14 : 8));
		if (cambia && (this.pista < .06F || this.dicho.isEmpty())) {
			this.dicho = dice;
		}
		Luces.rotulo(p, nombre, ritmo, this.titulo, this.dicho, this.pista, cx, base);
	}
}
