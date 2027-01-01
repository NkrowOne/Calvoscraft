"""tics.py tics.csv [desde_ms] [hasta_ms]: resume lo que anota Medidor.java"""
import sys

filas = [tuple(map(float, l.split(","))) for l in open(sys.argv[1]) if l.count(",") == 2 and l.endswith("\n")]
desde = float(sys.argv[2]) if len(sys.argv) > 2 else 0
hasta = float(sys.argv[3]) if len(sys.argv) > 3 else 9e18
filas = [f for f in filas if desde <= f[0] <= hasta]
if not filas:
    raise SystemExit("sin un solo tic")
n = len(filas)
trabajo, periodo = sorted(f[1] for f in filas), sorted(f[2] for f in filas)


def corte(valores, parte):
    return valores[min(n - 1, int(n * parte))]


print(f"tics {n}  trabajo ms: media {sum(trabajo) / n:.1f} p50 {corte(trabajo, .5):.1f} p95 {corte(trabajo, .95):.1f}"
      f" p99 {corte(trabajo, .99):.1f} máx {trabajo[-1]:.0f} | TPS {1000 * n / sum(periodo):.2f} | periodos de más de "
      + ", ".join(f"{u} ms: {sum(p > u for p in periodo)}" for u in (75, 100, 250, 1000)) + f" | máx {periodo[-1]:.0f}")
