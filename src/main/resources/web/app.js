// ACME Voting · painel de apuração. Sem build: JS puro servido pelo WebServer.
"use strict";

const CADEIRAS = 9;
const MUNICIPIO_PADRAO = "Gramado";
const CORES_PARTIDO = { 1: "--alfa", 2: "--beta", 3: "--gama", 4: "--delta" };
const SVG_NS = "http://www.w3.org/2000/svg";

const numero = new Intl.NumberFormat("pt-BR");
const umaCasa = new Intl.NumberFormat("pt-BR", { minimumFractionDigits: 1, maximumFractionDigits: 1 });

const estado = {
  cargo: "prefeito",
  resumos: new Map(),   // nome → resumo vindo de /api/municipios
  formas: new Map(),    // nome → <path> do mapa
  selecionado: null,
  detalhe: null,
};

const $ = (id) => document.getElementById(id);

// ---------- utilidades ----------

function el(tag, props = {}, ...filhos) {
  const node = document.createElement(tag);
  for (const [chave, valor] of Object.entries(props)) {
    if (chave === "style") Object.assign(node.style, valor);
    else if (chave in node) node[chave] = valor;
    else node.setAttribute(chave, valor);
  }
  for (const filho of filhos.flat()) {
    if (filho != null) node.append(filho);
  }
  return node;
}

function svg(tag, attrs = {}) {
  const node = document.createElementNS(SVG_NS, tag);
  for (const [chave, valor] of Object.entries(attrs)) node.setAttribute(chave, valor);
  return node;
}

function cssVar(nome) {
  return getComputedStyle(document.documentElement).getPropertyValue(nome).trim();
}

function corPartido(numeroPartido) {
  return cssVar(CORES_PARTIDO[numeroPartido] || "--outros");
}

function hexParaRgb(hex) {
  const h = hex.replace("#", "");
  const cheio = h.length === 3 ? h.split("").map((c) => c + c).join("") : h;
  return [0, 2, 4].map((i) => parseInt(cheio.slice(i, i + 2), 16));
}

function misturar(hexA, hexB, t) {
  const a = hexParaRgb(hexA);
  const b = hexParaRgb(hexB);
  const c = a.map((v, i) => Math.round(v + (b[i] - v) * t));
  return `rgb(${c[0]}, ${c[1]}, ${c[2]})`;
}

function pct(fracao) {
  return `${umaCasa.format(fracao * 100)}%`;
}

function iniciais(nome) {
  const partes = nome.split(/\s+/).filter(Boolean);
  return (partes[0][0] + (partes.length > 1 ? partes[partes.length - 1][0] : "")).toUpperCase();
}

function primeiroNome(nome) {
  return nome.split(/\s+/)[0];
}

function normalizar(texto) {
  return texto.normalize("NFD").replace(/\p{Diacritic}/gu, "").toLowerCase().trim();
}

async function api(caminho, opcoes) {
  const resposta = await fetch(caminho, opcoes);
  const corpo = await resposta.json().catch(() => ({}));
  if (!resposta.ok) throw new Error(corpo.erro || `Erro ${resposta.status}`);
  return corpo;
}

let avisoTimer;
function avisar(texto) {
  const aviso = $("aviso");
  aviso.textContent = texto;
  aviso.hidden = false;
  clearTimeout(avisoTimer);
  avisoTimer = setTimeout(() => { aviso.hidden = true; }, 2600);
}

// ---------- mapa ----------

function desenharMapa(malha) {
  const mapa = $("mapa-rs");
  mapa.setAttribute("viewBox", `0 0 ${malha.largura} ${malha.altura}`);
  const lista = $("lista-municipios");
  for (const { nome, d } of malha.municipios) {
    const forma = svg("path", { d, "data-nome": nome });
    forma.append(svg("title"));
    forma.addEventListener("click", () => selecionar(nome));
    mapa.append(forma);
    estado.formas.set(nome, forma);
    lista.append(el("option", { value: nome }));
  }
}

function corDoMunicipio(resumo) {
  const neutro = cssVar("--neutro-mapa");
  if (!resumo) return neutro;
  if (estado.cargo === "vereadores") {
    const bancada = resumo.maiorBancada;
    return bancada ? misturar(neutro, corPartido(bancada.partidoNumero), 0.85) : neutro;
  }
  if (!resumo.lider || resumo.votos === 0) return neutro;
  const forca = Math.min(resumo.vantagemPontos / 30, 1);
  return misturar(neutro, corPartido(resumo.lider.partidoNumero), 0.3 + 0.7 * forca);
}

function legendaDoMunicipio(resumo) {
  if (!resumo) return "Sem candidatos";
  if (estado.cargo === "vereadores") {
    const b = resumo.maiorBancada;
    return b ? `${b.partido} · ${b.cadeiras} de ${CADEIRAS} cadeiras` : "Sem votos para vereador";
  }
  if (!resumo.lider || resumo.votos === 0) return "Sem votos";
  return `${primeiroNome(resumo.lider.nome)} +${umaCasa.format(resumo.vantagemPontos)}`;
}

function vencedorNoMapa(resumo) {
  if (!resumo) return null;
  if (estado.cargo === "vereadores") return resumo.maiorBancada;
  return resumo.votos > 0 ? resumo.lider : null;
}

function pintarMapa() {
  const contagem = new Map();
  for (const [nome, forma] of estado.formas) {
    const resumo = estado.resumos.get(nome);
    forma.style.fill = corDoMunicipio(resumo);
    forma.firstChild.textContent = `${nome} · ${legendaDoMunicipio(resumo)}`;
    const vencedor = vencedorNoMapa(resumo);
    if (vencedor) {
      const atual = contagem.get(vencedor.partido) || { n: 0, numero: vencedor.partidoNumero };
      atual.n++;
      contagem.set(vencedor.partido, atual);
    }
  }

  const ranking = [...contagem.entries()].sort((a, b) => b[1].n - a[1].n);
  const verbo = estado.cargo === "vereadores" ? "maior bancada em" : "lidera em";
  $("resumo-estado").textContent = ranking.length
    ? ranking.map(([partido, { n }], i) => (i === 0 ? `${partido} ${verbo} ${n}` : `${partido} em ${n}`)).join(" · ")
    : "Sem votos lançados";
  $("resumo-cor").style.background = ranking.length ? corPartido(ranking[0][1].numero) : cssVar("--outros");

  const escala = $("escala");
  escala.dataset.cargo = estado.cargo;
  const rotulos = estado.cargo === "vereadores" ? ["Alfa", "Beta", "Gama", "Delta"] : ["Alfa +30", "empate", "+30 Beta"];
  escala.querySelector(".escala-rotulos").replaceChildren(...rotulos.map((t) => el("span", {}, t)));
  marcarSelecionado();
}

function marcarSelecionado() {
  const pino = $("pino");
  const etiqueta = $("etiqueta");
  for (const forma of estado.formas.values()) forma.classList.remove("selecionado");
  const forma = estado.formas.get(estado.selecionado);
  if (!forma) {
    pino.hidden = true;
    etiqueta.hidden = true;
    return;
  }
  forma.classList.add("selecionado");
  forma.parentNode.append(forma); // traz o contorno para frente dos vizinhos

  const caixa = forma.getBBox();
  const visao = $("mapa-rs").viewBox.baseVal;
  const x = ((caixa.x + caixa.width / 2) / visao.width) * 100;
  const y = ((caixa.y + caixa.height / 2) / visao.height) * 100;
  for (const marcador of [pino, etiqueta]) {
    marcador.style.left = `${x}%`;
    marcador.style.top = `${y}%`;
    marcador.hidden = false;
  }
  etiqueta.textContent = `${estado.selecionado} · ${legendaDoMunicipio(estado.resumos.get(estado.selecionado))}`;
  // perto das bordas a etiqueta encosta para dentro do mapa
  const deslocamento = x > 75 ? "-90%" : x < 25 ? "-10%" : "-50%";
  etiqueta.style.transform = `translate(${deslocamento}, calc(-100% - 14px))`;
}

// ---------- placar ----------

function linhaCandidato(c, lado) {
  return el("div", { className: `candidato${lado === "direita" ? " candidato-direita" : ""}` },
    el("span", { className: "avatar", "aria-hidden": "true", style: { borderColor: corPartido(c.partidoNumero) } }, iniciais(c.nome)),
    el("div", {},
      el("div", { className: "nome" }, c.nome),
      el("div", { className: "meta" }, `${c.partido} · ${c.numero}`)));
}

function blocoPercentual(c, lado) {
  return el("div", { style: { textAlign: lado === "direita" ? "right" : "left" } },
    el("div", { className: "percentual", style: { color: corPartido(c.partidoNumero) } }, pct(c.percentual)),
    el("div", { className: "votos" }, `${numero.format(c.votos)} votos`));
}

function renderizarPlacar(d) {
  const { candidatos, votos } = d.prefeito;
  const disputa = $("disputa");
  $("trilha").textContent = `Eleição municipal · Prefeito · ${d.municipio} (RS)`;
  $("votos-lancados").textContent = `${numero.format(votos)} votos lançados`;

  if (votos === 0 || candidatos.length === 0) {
    $("titulo").textContent = `Aguardando votos em ${d.municipio}.`;
    disputa.replaceChildren(el("p", { className: "vazio" }, "Nenhum voto para prefeito foi lançado ainda."));
    return;
  }

  const [primeiro, segundo] = candidatos;
  const empate = segundo && segundo.votos === primeiro.votos;
  $("titulo").textContent = empate ? `Empate na disputa em ${d.municipio}.` : `${primeiro.nome} vence em ${d.municipio}.`;

  const partes = [];
  if (segundo) {
    const resto = votos - primeiro.votos - segundo.votos;
    partes.push(
      el("div", { className: "duelo" }, linhaCandidato(primeiro, "esquerda"), linhaCandidato(segundo, "direita")),
      el("div", { className: "percentuais" }, blocoPercentual(primeiro, "esquerda"), blocoPercentual(segundo, "direita")),
      el("div", {
        className: "barra", role: "img",
        "aria-label": `${primeiro.nome} ${pct(primeiro.percentual)}, ${segundo.nome} ${pct(segundo.percentual)}`,
      },
      el("span", { style: { flex: primeiro.votos, background: corPartido(primeiro.partidoNumero) } }),
      resto > 0 ? el("span", { style: { flex: resto, background: cssVar("--contorno") } }) : null,
      el("span", { style: { flex: segundo.votos, background: corPartido(segundo.partidoNumero) } }),
      el("span", { className: "meio", "aria-hidden": "true" })),
      el("div", { className: "diferenca" },
        el("span", {}, `${primeiroNome(primeiro.nome)} à frente por `,
          el("strong", {}, `${umaCasa.format(d.prefeito.vantagemPontos)} p.p.`)),
        el("span", {}, el("strong", {}, numero.format(primeiro.votos - segundo.votos)), " votos de diferença")));
  } else {
    partes.push(
      el("div", { className: "duelo" }, linhaCandidato(primeiro, "esquerda")),
      el("div", { className: "percentuais" }, blocoPercentual(primeiro, "esquerda")));
  }

  const demais = candidatos.slice(2);
  if (demais.length) {
    partes.push(el("ul", { className: "demais" }, demais.map((c) => el("li", {},
      el("span", { className: "avatar avatar-pequeno", "aria-hidden": "true", style: { borderColor: corPartido(c.partidoNumero) } }, iniciais(c.nome)),
      el("span", {}, c.nome, el("span", { className: "meta" }, ` · ${c.partido} · ${c.numero}`)),
      el("strong", {}, pct(c.percentual))))));
  }
  disputa.replaceChildren(...partes);
}

// ---------- câmara ----------

function renderizarCamara(d) {
  const { cadeiras, partidos } = d.camara;
  const comCadeira = partidos.filter((p) => p.cadeiras > 0);
  const lider = comCadeira[0];
  $("titulo-camara").textContent = lider
    ? `${lider.partido} fica com ${lider.cadeiras} das ${cadeiras} cadeiras.`
    : "Sem votos para vereador ainda.";

  const assentos = comCadeira.flatMap((p) => Array(p.cadeiras).fill(p.partidoNumero));
  const raio = 112;
  const raioAssento = Math.min(15, (Math.PI * raio) / Math.max(cadeiras - 1, 1) / 2.2);
  const circulos = [];
  for (let i = 0; i < cadeiras; i++) {
    const angulo = cadeiras === 1 ? Math.PI / 2 : Math.PI - (Math.PI * i) / (cadeiras - 1);
    circulos.push(svg("circle", {
      cx: (150 + raio * Math.cos(angulo)).toFixed(1),
      cy: (138 - raio * Math.sin(angulo)).toFixed(1),
      r: raioAssento.toFixed(1),
      fill: assentos[i] ? corPartido(assentos[i]) : cssVar("--superficie"),
    }));
  }
  const total = svg("text", { x: 150, y: 134, "text-anchor": "middle", "font-size": 28, "font-weight": 700 });
  total.textContent = cadeiras;
  const hemiciclo = $("hemiciclo");
  hemiciclo.replaceChildren(...circulos, total);
  hemiciclo.setAttribute("aria-label",
    `Cadeiras: ${comCadeira.map((p) => `${p.partido} ${p.cadeiras}`).join(", ") || "nenhuma distribuída"}`);

  $("bancadas").replaceChildren(...comCadeira.map((p) => el("li", {},
    el("span", { className: "bolinha", style: { background: corPartido(p.partidoNumero) } }),
    el("span", {}, p.partido),
    el("strong", {}, String(p.cadeiras)))));

  // eleitos: os mais votados de cada partido, até o número de cadeiras dele
  const eleitos = comCadeira.flatMap((p) => d.vereadores.candidatos
    .filter((c) => c.partidoNumero === p.partidoNumero)
    .slice(0, p.cadeiras));
  eleitos.sort((a, b) => b.votos - a.votos);
  $("eleitos").replaceChildren(...eleitos.map((c) => el("li", {},
    c.nome, el("span", { className: "meta" }, `${c.partido} · ${numero.format(c.votos)} votos`))));
  $("ver-eleitos").hidden = eleitos.length === 0;
}

// ---------- seleção ----------

async function selecionar(nome, { rolar = false } = {}) {
  try {
    const detalhe = await api(`/api/municipios/${encodeURIComponent(nome)}?cadeiras=${CADEIRAS}`);
    estado.selecionado = detalhe.municipio;
    estado.detalhe = detalhe;
    renderizarPlacar(detalhe);
    renderizarCamara(detalhe);
    marcarSelecionado();
    $("busca").value = "";
    history.replaceState(null, "", `#${encodeURIComponent(detalhe.municipio)}`);
    document.title = `${detalhe.municipio} · ACME Voting`;
    if (rolar) $("topo").scrollIntoView({ behavior: "smooth" });
  } catch (erro) {
    avisar(erro.message);
  }
}

async function carregarResumos() {
  const { municipios } = await api(`/api/municipios?cadeiras=${CADEIRAS}`);
  estado.resumos = new Map(municipios.map((m) => [m.nome, m]));
  pintarMapa();
}

// ---------- ações ----------

function abrirLancamento() {
  const d = estado.detalhe;
  if (!d) return;
  $("lancar-municipio").textContent = `${d.municipio} (RS)`;
  const grupo = (rotulo, lista) => el("optgroup", { label: rotulo },
    lista.map((c) => el("option", { value: c.numero }, `${c.numero} · ${c.nome} (${c.partido})`)));
  $("lancar-candidato").replaceChildren(
    grupo("Prefeito", d.prefeito.candidatos), grupo("Vereadores", d.vereadores.candidatos));
  $("lancar-votos").value = "";
  $("lancar-erro").textContent = "";
  $("lancar").showModal();
  $("lancar-votos").focus();
}

async function lancarVotos(evento) {
  evento.preventDefault();
  const votos = Number($("lancar-votos").value);
  const candidato = Number($("lancar-candidato").value);
  if (!Number.isInteger(votos) || votos < 1 || votos > 1_000_000) {
    $("lancar-erro").textContent = "Informe um número inteiro de votos entre 1 e 1.000.000.";
    return;
  }
  try {
    const detalhe = await api(`/api/votos?cadeiras=${CADEIRAS}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ numero: candidato, municipio: estado.selecionado, votos }),
    });
    estado.detalhe = detalhe;
    renderizarPlacar(detalhe);
    renderizarCamara(detalhe);
    $("lancar").close();
    await carregarResumos();
    avisar(`${numero.format(votos)} votos lançados em ${detalhe.municipio}.`);
  } catch (erro) {
    $("lancar-erro").textContent = erro.message;
  }
}

async function compartilhar() {
  const url = location.href;
  try {
    if (navigator.share) {
      await navigator.share({ title: document.title, url });
    } else {
      await navigator.clipboard.writeText(url);
      avisar("Link copiado.");
    }
  } catch (erro) {
    if (erro.name !== "AbortError") avisar("Não foi possível compartilhar o link.");
  }
}

function alternarTema() {
  const claro = document.documentElement.dataset.tema !== "claro";
  if (claro) document.documentElement.dataset.tema = "claro";
  else delete document.documentElement.dataset.tema;
  try { localStorage.setItem("acme-tema", claro ? "claro" : "escuro"); } catch (e) { /* sem storage */ }
  $("tema").setAttribute("aria-label", claro ? "Usar tema escuro" : "Usar tema claro");
  pintarMapa();
  if (estado.detalhe) {
    renderizarPlacar(estado.detalhe);
    renderizarCamara(estado.detalhe);
  }
}

function buscar() {
  const termo = normalizar($("busca").value);
  if (!termo) return;
  const nomes = [...estado.formas.keys()];
  const nome = nomes.find((n) => normalizar(n) === termo) || nomes.find((n) => normalizar(n).startsWith(termo));
  if (nome) selecionar(nome, { rolar: true });
  else avisar("Município não encontrado.");
}

function ligarEventos() {
  $("abrir-lancar").addEventListener("click", abrirLancamento);
  $("cancelar-lancar").addEventListener("click", () => $("lancar").close());
  $("form-lancar").addEventListener("submit", lancarVotos);
  $("compartilhar").addEventListener("click", compartilhar);
  $("compartilhar-topo").addEventListener("click", compartilhar);
  $("tema").addEventListener("click", alternarTema);
  if (document.documentElement.dataset.tema === "claro") $("tema").setAttribute("aria-label", "Usar tema escuro");

  $("ver-eleitos").addEventListener("click", (e) => {
    const lista = $("eleitos");
    lista.hidden = !lista.hidden;
    e.currentTarget.setAttribute("aria-expanded", String(!lista.hidden));
    e.currentTarget.textContent = lista.hidden ? "Ver eleitos" : "Ocultar eleitos";
  });

  for (const aba of document.querySelectorAll("[role=tab][data-cargo]")) {
    aba.addEventListener("click", () => {
      estado.cargo = aba.dataset.cargo;
      for (const outra of document.querySelectorAll("[role=tab][data-cargo]")) {
        outra.setAttribute("aria-selected", String(outra === aba));
      }
      pintarMapa();
    });
  }

  $("busca").addEventListener("change", buscar);
  $("busca").addEventListener("keydown", (e) => { if (e.key === "Enter") buscar(); });

  for (const link of document.querySelectorAll("[data-rolar]")) {
    link.addEventListener("click", (e) => {
      e.preventDefault();
      $(link.dataset.rolar).scrollIntoView({ behavior: "smooth", block: "start" });
      for (const outro of document.querySelectorAll("[data-rolar]")) outro.removeAttribute("aria-current");
      link.setAttribute("aria-current", "page");
      if (link.dataset.rolar === "mapa") $("busca").focus({ preventScroll: true });
    });
  }

  addEventListener("hashchange", () => {
    const nome = decodeURIComponent(location.hash.slice(1));
    if (nome && nome !== estado.selecionado && estado.formas.has(nome)) selecionar(nome);
  });
}

async function iniciar() {
  ligarEventos();
  try {
    const malha = await fetch("/rs-municipios.json").then((r) => r.json());
    desenharMapa(malha);
    await carregarResumos();
    const pedido = decodeURIComponent(location.hash.slice(1));
    const inicial = estado.formas.has(pedido) ? pedido
      : estado.formas.has(MUNICIPIO_PADRAO) ? MUNICIPIO_PADRAO : [...estado.resumos.keys()][0];
    if (inicial) await selecionar(inicial);
  } catch (erro) {
    $("titulo").textContent = "Não foi possível carregar a apuração.";
    avisar(erro.message);
  }
}

iniciar();
