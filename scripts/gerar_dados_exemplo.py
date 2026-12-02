#!/usr/bin/env python3
"""Gera os arquivos estáticos do painel a partir da malha municipal do RS.

Entrada: GeoJSON dos municípios do RS (IBGE, redistribuído pelo projeto
geodata-br, licença MIT):
  https://raw.githubusercontent.com/tbrugz/geodata-br/master/geojson/geojs-43-mun.json

Saídas (determinísticas, mesma semente → mesmos arquivos):
  src/main/resources/web/rs-municipios.json   contornos simplificados em SVG
  src/main/resources/demo/apuracao-exemplo.csv votos fictícios por município

Uso:
  python3 scripts/gerar_dados_exemplo.py caminho/geojs-43-mun.json

Os votos são inventados: servem só para o painel ter o que mostrar.
"""
import csv
import json
import math
import random
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAP_OUT = ROOT / "src/main/resources/web/rs-municipios.json"
CSV_OUT = ROOT / "src/main/resources/demo/apuracao-exemplo.csv"

WIDTH = 560
POINTS_PER_RING = 40
SEED = 2026

# votos aproximados das maiores cidades, para o exemplo não deixar a capital minúscula
LARGE_CITIES = {"Porto Alegre": 860_000, "Caxias do Sul": 270_000, "Pelotas": 200_000, "Canoas": 200_000,
                "Santa Maria": 160_000, "Gravataí": 160_000, "Viamão": 140_000, "Novo Hamburgo": 145_000,
                "São Leopoldo": 130_000, "Passo Fundo": 120_000}

PARTIES = [(1, "Alfa"), (2, "Beta"), (3, "Gama"), (4, "Delta")]
FIRST = ["Helena", "Rui", "Marta", "Joana", "Paulo", "Lúcia", "Carlos", "Ana", "Bruno", "Clara",
         "Diego", "Elisa", "Fábio", "Gabriela", "Hugo", "Inês", "João", "Karina", "Léo", "Mariana",
         "Nelson", "Olívia", "Pedro", "Rita", "Sérgio", "Tânia", "Vítor", "Zélia"]
LAST = ["Prado", "Teixeira", "Lopes", "Moraes", "Becker", "Schmitt", "Rocha", "Farias", "Kunz",
        "Medeiros", "Vargas", "Pereira", "Bauer", "Silveira", "Antunes", "Zanella", "Costa", "Dias"]


def polygons(feature):
    geom = feature["geometry"]
    return geom["coordinates"] if geom["type"] == "MultiPolygon" else [geom["coordinates"]]


def project(features):
    lon_factor = math.cos(math.radians(-30))
    pts = [(lon * lon_factor, -lat)
           for f in features for poly in polygons(f) for ring in poly for lon, lat in ring]
    min_x, max_x = min(p[0] for p in pts), max(p[0] for p in pts)
    min_y, max_y = min(p[1] for p in pts), max(p[1] for p in pts)
    scale = WIDTH / (max_x - min_x)
    height = round((max_y - min_y) * scale)

    def to_svg(lon, lat):
        return (round((lon * lon_factor - min_x) * scale, 1), round((-lat - min_y) * scale, 1))

    return to_svg, height


def ring_path(ring, to_svg):
    step = max(1, len(ring) // POINTS_PER_RING)
    pts = [to_svg(*p) for p in ring[::step]]
    return "M" + "L".join(f"{x:g},{y:g}" for x, y in pts) + "Z"


def build_map(features):
    to_svg, height = project(features)
    shapes = []
    for f in features:
        # só o anel externo de cada polígono: furos não aparecem nessa escala
        d = "".join(ring_path(poly[0], to_svg) for poly in polygons(f))
        shapes.append({"nome": f["properties"]["name"], "d": d})
    return {"largura": WIDTH, "altura": height, "fonte": "IBGE via geodata-br", "municipios": shapes}


def person(rng, used):
    while True:
        name = f"{rng.choice(FIRST)} {rng.choice(LAST)}"
        if name not in used:
            used.add(name)
            return name


def split(total, weights):
    s = sum(weights)
    return [max(1, round(total * w / s)) for w in weights]


def municipality_rows(name, rng):
    used = set()
    if name == "Gramado":
        # caso usado como destaque no painel: Helena +8,1 p.p.
        mayors = [(10001, "Helena Prado", 1, 10_779), (10002, "Rui Teixeira", 2, 8_901),
                  (10003, "Marta Lopes", 3, 3_500)]
        used.update(m[1] for m in mayors)
    else:
        electorate = LARGE_CITIES.get(name) or int(rng.lognormvariate(8.8, 1.0)) + 1_500
        lean = rng.uniform(-0.25, 0.25)
        votes = split(electorate, [0.42 + lean, 0.42 - lean, rng.uniform(0.05, 0.2)])
        mayors = [(10001 + i, person(rng, used), PARTIES[i][0], votes[i]) for i in range(3)]

    rows = [(name, num, cand, party, v) for num, cand, party, v in mayors]
    councilor_total = sum(m[3] for m in mayors)
    party_votes = split(councilor_total, [rng.uniform(0.6, 1.4) * w for w in (0.38, 0.32, 0.18, 0.12)])
    for (party, _), pv in zip(PARTIES, party_votes):
        for j, cv in enumerate(split(pv, [rng.uniform(0.5, 1.5) for _ in range(2)])):
            rows.append((name, party * 100 + j + 1, person(rng, used), party, cv))
    return rows


def main(geojson_path):
    features = sorted(json.loads(Path(geojson_path).read_text(encoding="utf-8"))["features"],
                      key=lambda f: f["properties"]["name"])
    MAP_OUT.write_text(json.dumps(build_map(features), ensure_ascii=False, separators=(",", ":")),
                       encoding="utf-8")

    rng = random.Random(SEED)
    names = dict(PARTIES)
    with CSV_OUT.open("w", newline="", encoding="utf-8") as out:
        writer = csv.writer(out, delimiter=";", lineterminator="\n")
        writer.writerow(["municipio", "numero", "nome", "partido_numero", "partido_nome", "votos"])
        for f in features:
            for city, number, cand, party, votes in municipality_rows(f["properties"]["name"], rng):
                writer.writerow([city, number, cand, party, names[party], votes])
    print(f"{len(features)} municípios → {MAP_OUT.name}, {CSV_OUT.name}")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1])
