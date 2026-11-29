// Front du prototype. Le back vérifie toutes les règles ; l'écran affiche ses messages tels quels.
// Exceptions : le contrôle d'équilibre de l'éditeur de version et l'aperçu de la génération, calculés ici pour aider la saisie.
// Le moteur reste seul juge à l'envoi.
const API = window.MOTEUR_API.replace(/\/$/, "");
const $ = (s, el = document) => el.querySelector(s);
const $$ = (s, el = document) => [...el.querySelectorAll(s)];
let param = null;

// ---------- Rôle courant (traçabilité et règle des 4 yeux) ----------
const choixRole = $("#role");
function lireStockage(cle) { try { return localStorage.getItem(cle); } catch { return null; } }
function ecrireStockage(cle, v) { try { localStorage.setItem(cle, v); } catch { /* navigation privée */ } }
choixRole.value = lireStockage("role") || "gestionnaire";
const utilisateur = () => choixRole.value;
choixRole.onchange = () => {
  ecrireStockage("role", choixRole.value);
  message(`Vous agissez maintenant en tant que ${choixRole.value}.`);
};

// ---------- API ----------
async function api(chemin, options = {}) {
  let rep;
  try {
    rep = await fetch(API + chemin, { ...options, headers: { "Content-Type": "application/json", "X-Utilisateur": utilisateur() } });
  } catch {
    throw new Error("Le serveur ne répond pas. S'il était en veille, réessayez dans une minute.");
  }
  if (rep.status === 204) return null;
  const corps = await rep.json().catch(() => null);
  if (!rep.ok) {
    const erreur = new Error(corps?.message || `Le serveur a répondu ${rep.status}.`);
    erreur.code = corps?.code;
    throw erreur;
  }
  return corps;
}
const post = (chemin, corps) => api(chemin, { method: "POST", body: JSON.stringify(corps ?? {}) });

// ---------- Messages ----------
let minuterie;
function message(texte, ok = true) {
  const m = $("#message");
  m.textContent = texte;
  m.className = "message " + (ok ? "ok" : "ko");
  m.hidden = false;
  clearTimeout(minuterie);
  minuterie = setTimeout(() => { m.hidden = true; }, ok ? 4000 : 10000);
}

// ---------- Construction d'éléments (textContent : aucune injection HTML) ----------
function el(balise, attrs = {}, ...enfants) {
  const n = document.createElement(balise);
  Object.entries(attrs).forEach(([k, v]) => {
    if (v === undefined || v === false) return;
    if (k === "class") n.className = v;
    else if (k.startsWith("on")) n[k] = v;
    else n.setAttribute(k, v === true ? "" : v);
  });
  enfants.flat().forEach((e) => n.append(e instanceof Node ? e : document.createTextNode(e ?? "")));
  return n;
}
const montant = (n) => (n == null || n === "" ? "" : Number(n).toLocaleString("fr-FR", { maximumFractionDigits: 2 }));
const LIBELLES_STATUT = {
  BROUILLON: "Brouillon", TRANSMIS: "Transmis", VERIFIE: "Vérifié", ACTIF: "Actif", EXPIRE: "Expiré",
  DESACTIVE: "Désactivé", REJETE: "Rejeté", INACTIF: "Inactif", VALIDEE: "Validée", ANNULEE: "Annulée",
};
const statut = (s) => el("span", { class: "statut " + s }, LIBELLES_STATUT[s] || s);
const dateFr = (d) => (d ? String(d).slice(0, 10).split("-").reverse().join("/") : "");
const aujourdhui = () => new Date().toISOString().slice(0, 10);
const typeDe = (id) => param?.types.find((t) => t.id === id);
const evtDe = (id) => param?.evenements.find((e) => e.id === id);
const srcDe = (id) => param?.sources.find((s) => s.id === id);
const sourcesDe = (idEvt) => param.sources.filter((s) => s.idEvenement === idEvt);
const versionsDe = (idEvt) => param.versions.filter((v) => v.idEvenement === idEvt).sort((a, b) => b.numeroVersion - a.numeroVersion);
const nbMouvements = (v) => v.definitions.reduce((n, d) => n + d.mouvements.length, 0);
const couvre = (v, d) => d >= v.dateDebutValidite && (!v.dateFinValidite || d <= v.dateFinValidite);
const versionActive = (idEvt, d) => param.versions.find((v) => v.idEvenement === idEvt && v.statut === "ACTIF" && couvre(v, d));

// Même règle que le moteur : MONTANT, ou MONTANT * coefficient.
function coefficient(formule) {
  const f = String(formule || "MONTANT").trim().toUpperCase();
  if (f === "MONTANT") return 1;
  const m = /^MONTANT\s*\*\s*(\d+(?:[.,]\d+)?)$/.exec(f);
  const k = m ? Number(m[1].replace(",", ".")) : NaN;
  return k > 0 ? k : NaN;
}

// ---------- Navigation ----------
function allerA(etape) {
  $$(".etape").forEach((b) => b.classList.toggle("actif", b.dataset.etape === etape));
  $$(".panneau").forEach((p) => { p.hidden = p.id !== etape; });
  if (etape === "generer") preparerGeneration();
  if (etape === "ecritures" || etape === "mouvements") chargerEcritures();
  if (etape === "retours") chargerRetours();
  window.scrollTo(0, 0);
}
$$(".etape").forEach((b) => b.onclick = () => allerA(b.dataset.etape));
function ouvrirBloc(nom) {
  allerA("parametrage");
  $$("#sous-plan button").forEach((x) => x.classList.toggle("actif", x.dataset.param === nom));
  $$(".bloc").forEach((p) => { p.hidden = p.dataset.bloc !== nom; });
}
$$("#sous-plan button").forEach((b) => b.onclick = () => ouvrirBloc(b.dataset.param));

// =================== 1. PARAMÉTRER ===================
async function chargerParametrage() {
  param = await api("/api/parametrage");
  for (const k of ["types", "evenements", "versions"]) {
    $("#n-" + k).textContent = param[k].length;
    $(`#sous-plan button[data-param="${k}"]`).classList.toggle("rempli", param[k].length > 0);
  }
  remplirListes();
  afficherTypes();
  afficherEvenements();
  afficherVersions();
}

function remplirListes() {
  const sources = {
    types: param.types.filter((t) => t.statut === "ACTIF").map((t) => [t.id, `${t.code} · ${t.libelle}`]),
    evenements: param.evenements.map((e) => [e.id, `${e.code} · ${e.libelle}`]),
  };
  $$("select[data-liste]").forEach((s) => {
    const choisi = s.value;
    s.replaceChildren(...sources[s.dataset.liste].map(([v, t]) => new Option(t, v)));
    if (choisi && sources[s.dataset.liste].some(([v]) => String(v) === choisi)) s.value = choisi;
  });
  const vt = $("#v-type"), choixType = vt.value;
  vt.replaceChildren(new Option("Tous les types d'événements", ""), ...param.types.map((t) => new Option(`${t.code} · ${t.libelle}`, t.id)));
  vt.value = choixType;
}

function tableau(id, lignes, nbColonnes, siVide) {
  const corps = $("#" + id);
  if (!lignes.length) { corps.replaceChildren(el("tr", {}, el("td", { colspan: nbColonnes, class: "vide" }, siVide))); return; }
  corps.replaceChildren(...lignes.map((cellules) => el("tr", {}, cellules.map((c) => el("td", {}, c)))));
}

// Le modèle du lead ne supprime pas : on active ou désactive (statut ACTIF / INACTIF).
function basculer(chemin, objet, nom) {
  const actif = objet.statut === "ACTIF";
  return el("button", { type: "button", class: actif ? "effacer" : "lien", onclick: async () => {
    try {
      await api(chemin, { method: "PUT", body: JSON.stringify({ statut: actif ? "INACTIF" : "ACTIF" }) });
      message(`${nom} ${actif ? "désactivé" : "réactivé"}.`);
      await chargerParametrage();
    } catch (e) { message(e.message, false); }
  } }, actif ? "Désactiver" : "Réactiver");
}

function afficherTypes() {
  tableau("t-types", param.types.map((t) => [t.code, t.libelle,
    String(param.evenements.filter((e) => e.idTypeEvenement === t.id).length), statut(t.statut),
    basculer(`/api/parametrage/types/${t.id}/statut`, t, `Type ${t.code}`)]), 5,
    "Aucun type d'événement. Ajoutez le premier avec la ligne ci-dessus.");
}

function afficherEvenements() {
  tableau("t-evenements", param.evenements.map((e) => [e.code, e.libelle, typeDe(e.idTypeEvenement)?.code ?? "",
    el("button", { type: "button", class: "lien", onclick: () => { $("#s-choix").value = e.id; afficherSources(); $("#zone-sources").scrollIntoView({ behavior: "smooth" }); } },
      `${sourcesDe(e.id).length} source(s)`),
    statut(e.statut), basculer(`/api/parametrage/evenements/${e.id}/statut`, e, `Événement ${e.code}`)]), 6,
    "Aucun événement. Il faut d'abord un type d'événement.");
  afficherSources();
}

function afficherSources() {
  const id = Number($("#s-choix").value);
  const e = evtDe(id);
  $("#s-evenement").textContent = e ? e.code : "l'événement";
  tableau("t-sources", e ? sourcesDe(id).map((s) => [s.code, s.libelle, statut(s.statut),
    basculer(`/api/parametrage/sources/${s.id}/statut`, s, `Source ${s.code}`)]) : [], 4,
    e ? "Aucune source pour cet événement. Sans source, une ligne d'écriture ne sait pas quel montant prendre." : "Créez d'abord un événement.");
}
$("#s-choix").onchange = afficherSources;

function brancher(idForm, chemin, nom, avant = (x) => x) {
  $("#" + idForm).onsubmit = async (ev) => {
    ev.preventDefault();
    const garde = idForm === "f-sources" ? ev.target.idEvenement.value : null;
    try {
      await post(chemin, avant(Object.fromEntries(new FormData(ev.target).entries())));
      message(`${nom} ajouté(e).`);
      ev.target.reset();
      await chargerParametrage();
      if (garde) { $("#s-choix").value = garde; afficherSources(); }
    } catch (e) { message(e.message, false); }
  };
}
brancher("f-types", "/api/parametrage/types", "Type d'événement");
brancher("f-evenements", "/api/parametrage/evenements", "Événement", (d) => ({ ...d, idTypeEvenement: Number(d.idTypeEvenement) }));
brancher("f-sources", "/api/parametrage/sources", "Source de valeur", (d) => ({ ...d, idEvenement: Number(d.idEvenement) }));

// ---------- Versions : un seul écran, comme la maquette du lead ----------
let vEvt = null;          // événement choisi
let vMode = "liste";      // liste | detail | edition
let vVersion = null;      // version consultée
let brouillon = null;     // version en cours de saisie
const DEVISES = ["XOF", "DTS", "EUR", "USD"];
const COMPTES_EXEMPLE = ["4711000", "1711000", "5711000", "5721000", "6611000", "2411000", "4011000"];

$("#v-type").onchange = () => { vMode = "liste"; afficherVersions(); };

function afficherVersions() {
  const filtre = $("#v-type").value;
  const evts = param.evenements.filter((e) => !filtre || String(e.idTypeEvenement) === filtre);
  if (!evts.some((e) => e.id === vEvt)) { vEvt = evts[0]?.id ?? null; vMode = "liste"; }
  $("#v-evenements").replaceChildren(...(evts.length ? evts.map((e) => {
    const n = versionsDe(e.id).length;
    return el("button", { type: "button", class: "item" + (e.id === vEvt ? " actif" : ""), onclick: () => { vEvt = e.id; vMode = "liste"; afficherVersions(); } },
      el("b", {}, e.libelle), el("span", {}, `${e.code} · ${typeDe(e.idTypeEvenement)?.code ?? ""} · ${n} version${n > 1 ? "s" : ""}`));
  }) : [el("p", { class: "vide" }, "Aucun événement pour ce filtre.")]));
  const zone = $("#v-contenu");
  if (!vEvt) { zone.replaceChildren(el("p", { class: "vide" }, "Créez d'abord un événement et ses sources de valeur.")); return; }
  if (vMode === "edition") zone.replaceChildren(editeur());
  else if (vMode === "detail" && param.versions.some((v) => v.id === vVersion)) zone.replaceChildren(detailVersion(param.versions.find((v) => v.id === vVersion)));
  else zone.replaceChildren(listeVersions());
}

function listeVersions() {
  const e = evtDe(vEvt);
  const vv = versionsDe(vEvt);
  return el("div", {},
    el("div", { class: "entete-version" }, el("h2", {}, e.libelle),
      el("button", { type: "button", onclick: () => nouveauBrouillon() }, "＋ Nouvelle version")),
    el("table", {}, el("thead", {}, el("tr", {}, ["Version", "Validité", "État", "Contenu", ""].map((t) => el("th", {}, t)))),
      el("tbody", {}, vv.length ? vv.map((v) => el("tr", {},
        el("td", {}, `v${v.numeroVersion}`),
        el("td", {}, `${dateFr(v.dateDebutValidite)} → ${v.dateFinValidite ? dateFr(v.dateFinValidite) : "sans fin"}`),
        el("td", {}, statut(v.statut)),
        el("td", {}, `${v.definitions.length} écriture(s) · ${nbMouvements(v)} mouvement(s)`),
        el("td", {}, el("button", { type: "button", class: "lien", onclick: () => { vVersion = v.id; vMode = "detail"; afficherVersions(); } }, "Consulter"))))
        : [el("tr", {}, el("td", { colspan: 5, class: "vide" }, "Aucune version. Sans version active, l'événement ne produit pas d'écriture."))])));
}

const ETAPES = [["BROUILLON", "Brouillon"], ["TRANSMIS", "Transmis"], ["VERIFIE", "Vérifié"], ["ACTIF", "Actif"], ["FIN", "Expiré / désactivé"]];
function frise(s) {
  let idx = s === "EXPIRE" || s === "DESACTIVE" ? 4 : ETAPES.findIndex(([c]) => c === s);
  if (s === "REJETE") return el("div", { class: "frise rejet" }, el("span", {}, "Rejetée : remettez-la en brouillon pour la corriger."));
  if (idx < 0) idx = 0;
  return el("ol", { class: "frise" }, ETAPES.map(([, l], i) =>
    el("li", { class: (i < idx ? "fait" : "") + (i === idx ? " courant" : "") }, el("span", {}, i <= idx ? "✓" : String(i + 1)), l)));
}

const ACTIONS = {
  BROUILLON: [["TRANSMETTRE", "Transmettre pour vérification"]],
  TRANSMIS: [["VERIFIER", "Vérifier"], ["REJETER", "Rejeter"]],
  VERIFIE: [["ACTIVER", "Activer"], ["REJETER", "Rejeter"]],
  ACTIF: [["EXPIRER", "Expirer"], ["DESACTIVER", "Désactiver"]],
  REJETE: [["REMETTRE_EN_BROUILLON", "Remettre en brouillon"]],
};

function detailVersion(v) {
  const e = evtDe(v.idEvenement);
  const commentaire = el("textarea", { "aria-label": "Commentaire", placeholder: "Commentaire (obligatoire pour un rejet)" });
  const histo = el("ol", { class: "historique" }, el("li", { class: "vide" }, "Chargement de l'historique…"));
  api(`/api/parametrage/versions/${v.id}/historique`).then((h) => histo.replaceChildren(...h.map((x) => el("li", {},
    el("b", {}, x.action), ` · ${x.effectuePar} · ${new Date(x.dateAction).toLocaleString("fr-FR")}`,
    x.statutAvant && x.statutAvant !== x.statutApres ? ` · ${LIBELLES_STATUT[x.statutAvant]} → ${LIBELLES_STATUT[x.statutApres]}` : "",
    x.commentaire ? el("q", {}, x.commentaire) : "")))).catch((err) => histo.replaceChildren(el("li", {}, err.message)));
  const boutons = (ACTIONS[v.statut] || []).map(([action, libelle]) => el("button", { type: "button", class: action === "REJETER" || action === "DESACTIVER" ? "secondaire" : "", onclick: async () => {
    try {
      await post(`/api/parametrage/versions/${v.id}/transition`, { action, commentaire: commentaire.value, utilisateur: utilisateur() });
      message(`Version ${v.numeroVersion} : ${libelle.toLowerCase()}, c'est fait.`);
      await chargerParametrage();
    } catch (err) { message(err.message, false); }
  } }, libelle));
  if (v.statut === "BROUILLON") {
    boutons.unshift(el("button", { type: "button", class: "secondaire", onclick: () => modifierBrouillon(v) }, "Modifier"));
    boutons.push(el("button", { type: "button", class: "effacer", onclick: async () => {
      if (!confirm(`Supprimer le brouillon v${v.numeroVersion} ?`)) return;
      try { await api(`/api/parametrage/versions/${v.id}`, { method: "DELETE" }); message("Brouillon supprimé."); vMode = "liste"; await chargerParametrage(); }
      catch (err) { message(err.message, false); }
    } }, "Supprimer"));
  }
  return el("div", { class: "detail-version" },
    el("div", { class: "entete-version" },
      el("h2", {}, `${e.libelle} · version ${v.numeroVersion}`, statut(v.statut)),
      el("button", { type: "button", class: "lien", onclick: () => { vMode = "liste"; afficherVersions(); } }, "← Versions")),
    frise(v.statut),
    el("dl", { class: "meta-version" }, [
      ["Code événement", e.code], ["Type", typeDe(e.idTypeEvenement)?.libelle ?? ""],
      ["Début de validité", dateFr(v.dateDebutValidite)], ["Fin de validité", v.dateFinValidite ? dateFr(v.dateFinValidite) : "sans date de fin"],
      ["Créée par", v.creePar ?? ""], ...(v.commentaire ? [["Commentaire", v.commentaire]] : []),
    ].map(([t, d]) => el("div", {}, el("dt", {}, t), el("dd", {}, d)))),
    v.definitions.map((d, i) => el("div", { class: "definition" },
      el("h3", {}, `Écriture ${i + 1} · ${d.libelle}`),
      el("table", {}, el("thead", {}, el("tr", {}, ["N°", "Compte", "Sens", "Source du montant", "Formule", "Devise"].map((t) => el("th", {}, t)))),
        el("tbody", {}, d.mouvements.map((m) => el("tr", {},
          el("td", {}, String(m.numeroLigne)), el("td", {}, m.compteGeneral),
          el("td", { class: "sens-" + m.sens }, m.sens === "D" ? "Débit" : "Crédit"),
          el("td", {}, srcDe(m.idSourceValeur)?.libelle ?? "?"), el("td", {}, m.formule), el("td", {}, m.codeDevise))))))),
    el("div", { class: "circuit" }, el("h3", {}, "Circuit de validation"),
      boutons.length ? [commentaire, el("div", { class: "boutons" }, boutons)] : el("p", { class: "aide" }, "Cette version est terminée : elle reste consultable avec ses écritures.")),
    el("div", {}, el("h3", {}, "Historique"), histo));
}

// ---------- Éditeur de version (brouillon) ----------
function ligneVide(sens) {
  const s = sourcesDe(vEvt).find((x) => x.statut === "ACTIF");
  return { compteGeneral: "", sens, idSourceValeur: s?.id ?? null, formule: "MONTANT", codeDevise: "XOF" };
}
function nouveauBrouillon() {
  const derniere = versionsDe(vEvt)[0];
  brouillon = { id: null, numero: (derniere?.numeroVersion ?? 0) + 1, debut: aujourdhui(), fin: "", commentaire: "",
    definitions: [{ libelle: "Écriture 1", mouvements: [ligneVide("D"), ligneVide("C")] }] };
  vMode = "edition";
  afficherVersions();
}
function modifierBrouillon(v) {
  brouillon = { id: v.id, numero: v.numeroVersion, debut: v.dateDebutValidite, fin: v.dateFinValidite ?? "", commentaire: v.commentaire ?? "",
    definitions: v.definitions.map((d) => ({ libelle: d.libelle, mouvements: d.mouvements.map((m) => ({
      compteGeneral: m.compteGeneral, sens: m.sens, idSourceValeur: m.idSourceValeur, formule: m.formule, codeDevise: m.codeDevise })) })) };
  vMode = "edition";
  afficherVersions();
}

// Contrôle en direct : pour chaque source et chaque devise, le débit et le crédit prennent la même part.
function controleDefinition(d) {
  if (d.mouvements.length < 2) return [false, "Il faut au moins deux mouvements."];
  const ecarts = new Map();
  for (const m of d.mouvements) {
    const k = coefficient(m.formule);
    if (Number.isNaN(k)) return [false, `Formule « ${m.formule} » non prise en charge : MONTANT ou MONTANT * coefficient.`];
    if (!m.idSourceValeur) return [false, "Chaque ligne doit avoir une source."];
    const cle = `${srcDe(m.idSourceValeur)?.libelle} en ${m.codeDevise}`;
    ecarts.set(cle, (ecarts.get(cle) ?? 0) + (m.sens === "D" ? k : -k));
  }
  const faux = [...ecarts].filter(([, r]) => Math.abs(r) > 1e-9).map(([c]) => c);
  return faux.length ? [false, `Déséquilibrée pour « ${faux.join(" », « ")} » : le débit et le crédit doivent prendre la même part.`]
    : [true, "Équilibrée : chaque source est reprise autant au débit qu'au crédit."];
}

function editeur() {
  const e = evtDe(vEvt);
  const sources = sourcesDe(vEvt).filter((s) => s.statut === "ACTIF");
  const comptes = [...new Set([...COMPTES_EXEMPLE, ...param.versions.flatMap((v) => v.definitions.flatMap((d) => d.mouvements.map((m) => m.compteGeneral)))])];
  const liste = el("datalist", { id: "comptes-connus" }, comptes.map((c) => new Option(c)));
  const redessiner = () => afficherVersions();
  const champ = (obj, cle, attrs) => {
    const i = el("input", { ...attrs, value: obj[cle] ?? "" });
    i.oninput = () => { obj[cle] = i.value; majControles(); };
    return i;
  };
  const choix = (obj, cle, options, attrs, numerique) => {
    const s = el("select", attrs, options.map(([v, t]) => new Option(t, v)));
    s.value = obj[cle] ?? "";
    s.onchange = () => { obj[cle] = numerique ? Number(s.value) : s.value; majControles(); };
    return s;
  };
  const controles = [];
  const majControles = () => controles.forEach(([d, p]) => { const [ok, t] = controleDefinition(d); p.className = "controle " + (ok ? "ok" : "ko"); p.textContent = t; });

  const blocs = brouillon.definitions.map((d, di) => {
    const p = el("p", { class: "controle", "aria-live": "polite" });
    controles.push([d, p]);
    return el("div", { class: "definition edition" },
      el("div", { class: "ajout" },
        el("label", { class: "large" }, `Libellé de l'écriture ${di + 1}`, champ(d, "libelle", { "aria-label": "Libellé de l'écriture" })),
        el("button", { type: "button", class: "secondaire", onclick: () => { d.mouvements.push(ligneVide(d.mouvements.at(-1)?.sens === "D" ? "C" : "D")); redessiner(); } }, "＋ Mouvement"),
        brouillon.definitions.length > 1 ? el("button", { type: "button", class: "effacer", onclick: () => { brouillon.definitions.splice(di, 1); redessiner(); } }, "Supprimer l'écriture") : ""),
      el("table", { class: "saisie" },
        el("thead", {}, el("tr", {}, ["N°", "Compte", "Sens", "Source du montant", "Formule", "Devise", ""].map((t) => el("th", {}, t)))),
        el("tbody", {}, d.mouvements.map((m, mi) => el("tr", {},
          el("td", {}, String(mi + 1)),
          el("td", {}, champ(m, "compteGeneral", { list: "comptes-connus", "aria-label": "Compte général", placeholder: "4711000", required: true })),
          el("td", {}, choix(m, "sens", [["D", "Débit"], ["C", "Crédit"]], { "aria-label": "Sens" })),
          el("td", {}, sources.length ? choix(m, "idSourceValeur", sources.map((s) => [s.id, s.libelle]), { "aria-label": "Source du montant" }, true)
            : el("span", { class: "manque" }, "Aucune source : ajoutez-en à l'événement")),
          el("td", {}, champ(m, "formule", { "aria-label": "Formule", placeholder: "MONTANT" })),
          el("td", {}, choix(m, "codeDevise", DEVISES.map((x) => [x, x]), { "aria-label": "Devise" })),
          el("td", {}, d.mouvements.length > 2 ? el("button", { type: "button", class: "effacer", "aria-label": "Retirer la ligne", onclick: () => { d.mouvements.splice(mi, 1); redessiner(); } }, "Retirer") : ""))))),
      p);
  });
  queueMicrotask(majControles);

  const debut = el("input", { type: "date", value: brouillon.debut, required: true, oninput: (ev) => { brouillon.debut = ev.target.value; } });
  const fin = el("input", { type: "date", value: brouillon.fin, oninput: (ev) => { brouillon.fin = ev.target.value; } });
  const comm = el("input", { value: brouillon.commentaire, placeholder: "facultatif", oninput: (ev) => { brouillon.commentaire = ev.target.value; } });
  const enregistrer = async () => {
    const corps = { idEvenement: vEvt, dateDebutValidite: brouillon.debut || null, dateFinValidite: brouillon.fin || null,
      commentaire: brouillon.commentaire, utilisateur: utilisateur(), definitions: brouillon.definitions };
    try {
      const v = brouillon.id ? await api(`/api/parametrage/versions/${brouillon.id}`, { method: "PUT", body: JSON.stringify(corps) })
        : await post("/api/parametrage/versions", corps);
      message(`Version ${v.numeroVersion} enregistrée au statut Brouillon.`);
      brouillon = null; vVersion = v.id; vMode = "detail";
      await chargerParametrage();
    } catch (err) { message(err.message, false); }
  };
  return el("div", { class: "editeur-version" }, liste,
    el("div", { class: "entete-version" }, el("h2", {}, `${e.libelle} · version ${brouillon.numero}`, statut("BROUILLON")),
      el("button", { type: "button", class: "lien", onclick: () => { brouillon = null; vMode = "liste"; afficherVersions(); } }, "← Annuler")),
    el("div", { class: "ajout" },
      el("label", {}, "Début de validité", debut),
      el("label", {}, "Fin de validité (facultative)", fin),
      el("label", { class: "large" }, "Commentaire", comm)),
    el("p", { class: "aide" }, "Chaque écriture doit être équilibrée séparément. Une ligne reprend le montant de sa source multiplié par sa formule : MONTANT (100 %) ou MONTANT * 0.5 (50 %)."),
    blocs,
    el("div", { class: "pied" },
      el("button", { type: "button", class: "secondaire", onclick: () => { brouillon.definitions.push({ libelle: `Écriture ${brouillon.definitions.length + 1}`, mouvements: [ligneVide("D"), ligneVide("C")] }); redessiner(); } }, "＋ Écriture"),
      el("button", { type: "button", onclick: enregistrer }, "Enregistrer le brouillon")));
}

// =================== 2. GÉNÉRER ===================
async function preparerGeneration() {
  if (!param) await chargerParametrage();
  const sel = $("#g-evenement");
  const choisi = sel.value;
  const actifs = param.evenements.filter((e) => e.statut === "ACTIF" && param.versions.some((v) => v.idEvenement === e.id && v.statut === "ACTIF"));
  sel.replaceChildren(...actifs.map((e) => new Option(`${e.code} · ${e.libelle}`, e.code)));
  if (choisi && actifs.some((e) => e.code === choisi)) sel.value = choisi;
  if (!$("#g-date").value) $("#g-date").value = aujourdhui();
  champsMontants();
}
const evtChoisi = () => param.evenements.find((e) => e.code === $("#g-evenement").value);
const versionChoisie = () => { const e = evtChoisi(); return e && $("#g-date").value ? versionActive(e.id, $("#g-date").value) : null; };

function champsMontants() {
  const zone = $("#g-montants");
  const e = evtChoisi();
  const v = versionChoisie();
  $("#g-version").textContent = !e ? "" : v ? `Version appliquée : v${v.numeroVersion} (${dateFr(v.dateDebutValidite)} → ${v.dateFinValidite ? dateFr(v.dateFinValidite) : "sans fin"}), ${v.definitions.length} écriture(s).`
    : "Aucune version active à cette date : le moteur refusera.";
  if (!e) { zone.replaceChildren(el("p", { class: "vide" }, "Aucun événement n'a de version active. Activez-en une à l'étape 1.")); apercu(); return; }
  const ids = v ? [...new Set(v.definitions.flatMap((d) => d.mouvements.map((m) => m.idSourceValeur)))] : [];
  const anciens = Object.fromEntries($$("#g-montants input").map((i) => [i.name, i.value]));
  zone.replaceChildren(...ids.map((id) => { const s = srcDe(id); return el("label", {}, el("span", {}, s.libelle, el("small", {}, s.code)),
    el("input", { type: "number", step: "0.01", min: "0", inputmode: "decimal", name: s.code, required: true, value: anciens[s.code] ?? "", oninput: apercu })); }));
  apercu();
}
["#g-evenement", "#g-date"].forEach((s) => $(s).addEventListener("input", champsMontants));

function apercu() {
  const zone = $("#g-resultat");
  const v = versionChoisie();
  if (!v) { zone.replaceChildren(); return; }
  const saisis = Object.fromEntries($$("#g-montants input").map((i) => [i.name, i.value === "" ? null : Number(i.value)]));
  const rempli = Object.values(saisis).some((x) => x);
  zone.replaceChildren(...v.definitions.map((d) => {
    const lignes = d.mouvements.map((m) => {
      const base = saisis[srcDe(m.idSourceValeur)?.code];
      const val = base == null ? null : Math.round(base * coefficient(m.formule) * 100) / 100;
      return { compte: m.compteGeneral, devise: m.codeDevise, debit: m.sens === "D" ? val : null, credit: m.sens === "C" ? val : null };
    });
    const tD = lignes.reduce((s, l) => s + (l.debit || 0), 0), tC = lignes.reduce((s, l) => s + (l.credit || 0), 0);
    return piece({ apercu: true, titre: "Aperçu", info: d.libelle, info2: `Version ${v.numeroVersion}`, lignes, totalD: tD, totalC: tC,
      balance: !rempli ? ["neutre", "Saisissez les montants pour voir l'écriture se former.", ""]
        : Math.abs(tD - tC) < 0.005 ? ["ok", "Équilibrée : débit = crédit", `${montant(tD)} = ${montant(tC)}`]
          : ["ko", "Déséquilibrée : le moteur refusera", `${montant(tD)} ≠ ${montant(tC)}`] });
  }));
}

$("#f-generer").onsubmit = async (ev) => {
  ev.preventDefault();
  const f = ev.target;
  const montants = {};
  $$("#g-montants input").forEach((i) => { if (i.value !== "") montants[i.name] = Number(i.value); });
  try {
    const r = await post("/api/ecritures/generer", { codeEvenement: f.codeEvenement.value, dateComptable: f.dateComptable.value,
      dateValeur: f.dateValeur.value || null, libelle: f.libelle.value, applicationSource: f.applicationSource.value,
      referenceOperationSource: f.referenceOperationSource.value, utilisateur: utilisateur(), montants });
    message(`${r.length} écriture(s) équilibrée(s) générée(s), au statut Brouillon. Validez-les à l'étape 3.`);
    $("#g-resultat").replaceChildren(...r.map((e) => piecePour(e, null)));
  } catch (e) {
    apercu();
    $("#g-resultat").prepend(el("div", { class: "refus" }, el("b", {}, "Le moteur a refusé la génération"), e.message));
  }
};

// =================== La pièce comptable ===================
function piece({ apercu: estApercu, numero, titre, info, info2, statutPiece, lignes, totalD, totalC, balance, actions }) {
  return el("article", { class: "piece" + (estApercu ? " apercu" : "") },
    el("div", { class: "piece-tete" },
      el("div", {},
        el("div", { class: "piece-numero" + (numero ? "" : " brouillon") }, numero || titre),
        el("div", { class: "piece-info" }, info),
        info2 ? el("div", { class: "piece-info" }, info2) : ""),
      statutPiece ? statut(statutPiece) : ""),
    el("table", {},
      el("thead", {}, el("tr", {}, el("th", {}, "Compte"), el("th", { class: "col-debit" }, "Débit"), el("th", { class: "col-credit" }, "Crédit"))),
      el("tbody", {}, lignes.map((l) => el("tr", {},
        el("td", {}, l.compte || el("span", { class: "compte manque" }, "compte manquant"), l.devise ? el("span", { class: "compte" }, l.devise) : ""),
        el("td", { class: "col-debit" }, montant(l.debit)),
        el("td", { class: "col-credit" }, montant(l.credit))))),
      el("tfoot", {}, el("tr", {}, el("td", {}, "Total"), el("td", { class: "col-debit" }, montant(totalD)), el("td", { class: "col-credit" }, montant(totalC))))),
    el("div", { class: "balance " + balance[0] }, el("span", {}, balance[1]), el("span", {}, balance[2])),
    actions || "");
}

function piecePour(e, conteneur) {
  const actions = el("div", { class: "piece-actions" });
  const agir = (quoi, texte) => async () => {
    try {
      const r = await post(`/api/ecritures/${e.id}/${quoi}`, { utilisateur: utilisateur() });
      message(texte);
      if (conteneur) { conteneur.replaceChildren(piecePour(r, conteneur)); chargerEcritures(r.id); }
    } catch (err) { message(err.message, false); }
  };
  if (e.statut === "BROUILLON" && conteneur) {
    actions.append(el("p", {}, "Valider fige l'écriture : elle ne pourra plus être modifiée ni annulée."),
      el("button", { type: "button", class: "secondaire", onclick: () => { if (confirm("Annuler cette écriture ? Elle restera visible avec le statut « Annulée ».")) agir("annuler", "Écriture annulée.")(); } }, "Annuler l'écriture"),
      el("button", { type: "button", disabled: !e.equilibree, onclick: agir("valider", `Écriture ${e.reference} validée.`) }, "✓ Valider l'écriture"));
  } else if (e.statut === "VALIDEE") {
    actions.append(el("p", {}, `Validée par ${e.validePar} le ${new Date(e.dateValidation).toLocaleString("fr-FR")}. La pièce et la version utilisée sont conservées.`));
  } else if (e.statut === "ANNULEE") {
    actions.append(el("p", {}, "Annulée : elle reste visible pour la traçabilité."));
  }
  return piece({
    numero: e.reference, info: `${e.libelleEvenement ?? e.codeEvenement} · ${e.libelleDefinition ?? e.libelle} · ${dateFr(e.dateComptable)}`,
    info2: `Version ${e.numeroVersion} · créée par ${e.creePar}` + (e.applicationSource ? ` · source ${e.applicationSource}` : "") + (e.referenceOperationSource ? ` · réf. ${e.referenceOperationSource}` : ""),
    statutPiece: e.statut, totalD: e.totalDebit, totalC: e.totalCredit,
    lignes: e.mouvements.map((m) => ({ compte: m.compteGeneral, devise: m.codeDevise, debit: m.montantDebit, credit: m.montantCredit })),
    balance: e.equilibree ? ["ok", "Équilibrée : débit = crédit", `${montant(e.totalDebit)} = ${montant(e.totalCredit)} ${e.codeDevise}`] : ["ko", "Déséquilibrée", JSON.stringify(e.ecartsParDevise)],
    actions,
  });
}

// =================== 3 et 4. ÉCRITURES ET MOUVEMENTS ===================
let ecritures = [];
let ecritureChoisie = null;
async function chargerEcritures(idChoisi) {
  try { ecritures = await api("/api/ecritures"); } catch (e) { message(e.message, false); return; }
  if (idChoisi) ecritureChoisie = idChoisi;
  afficherEcritures();
  afficherMouvements();
}
function afficherEcritures() {
  const filtre = $("#e-filtre").value, q = $("#e-recherche").value.trim().toLowerCase();
  const liste = ecritures.filter((e) => (!filtre || e.statut === filtre)
    && (!q || [e.reference, e.codeEvenement, e.libelleEvenement].some((x) => String(x ?? "").toLowerCase().includes(q))));
  const corps = $("#t-ecritures");
  if (!liste.length) { corps.replaceChildren(el("tr", {}, el("td", { colspan: 5, class: "vide" }, ecritures.length ? "Aucune écriture pour ce filtre." : "Aucune écriture. Générez-en à l'étape 2."))); return; }
  corps.replaceChildren(...liste.map((e) => {
    const tr = el("tr", { tabindex: 0, class: e.id === ecritureChoisie ? "choisi" : "" }, el("td", {}, e.reference), el("td", {}, e.libelleEvenement ?? e.codeEvenement),
      el("td", {}, dateFr(e.dateComptable)), el("td", {}, statut(e.statut)), el("td", { class: "num" }, `${montant(e.totalDebit)} ${e.codeDevise}`));
    const ouvrir = () => { ecritureChoisie = e.id; $$("#t-ecritures tr").forEach((x) => x.classList.remove("choisi")); tr.classList.add("choisi"); $("#detail-ecriture").replaceChildren(piecePour(e, $("#detail-ecriture"))); };
    tr.onclick = ouvrir;
    tr.onkeydown = (k) => { if (k.key === "Enter" || k.key === " ") { k.preventDefault(); ouvrir(); } };
    if (e.id === ecritureChoisie) queueMicrotask(ouvrir);
    return tr;
  }));
}
$("#e-filtre").onchange = afficherEcritures;
$("#e-recherche").oninput = afficherEcritures;

function afficherMouvements() {
  const q = $("#m-recherche").value.trim().toLowerCase();
  const lignes = ecritures.flatMap((e) => e.mouvements.map((m) => ({ e, m })))
    .filter(({ e, m }) => !q || m.compteGeneral.toLowerCase().includes(q) || e.reference.toLowerCase().includes(q));
  tableau("t-mouvements", lignes.map(({ e, m }) => [
    el("button", { type: "button", class: "lien", onclick: () => { ecritureChoisie = e.id; allerA("ecritures"); } }, e.reference),
    statut(e.statut), m.compteGeneral, el("span", { class: "num" }, montant(m.montantDebit) || "—"), el("span", { class: "num" }, montant(m.montantCredit) || "—"), m.codeDevise]), 6,
    ecritures.length ? "Aucun mouvement pour cette recherche." : "Aucun mouvement. Générez des écritures à l'étape 2.");
}
$("#m-recherche").oninput = afficherMouvements;

// =================== 4. RETOURS ===================
const STATUTS_RETOUR = { NON_TESTE: "Non testé", VALIDE: "Valide", PAS_VALIDE: "Pas valide", RESTE_A_FAIRE: "Reste à faire" };
let retours = [];

async function chargerRetours() {
  try { retours = await api("/api/retours"); } catch (e) {
    const texte = /404/.test(e.message) && !e.code
      ? "La grille de retours n'est pas encore disponible sur le serveur : il est en cours de mise à jour. Réessayez dans quelques minutes."
      : e.message;
    $("#t-retours").replaceChildren(el("tr", {}, el("td", { colspan: 5, class: "vide" }, texte)));
    return;
  }
  afficherRetours();
}

function afficherBilan() {
  const compte = (s) => retours.filter((r) => r.statut === s).length;
  $("#r-bilan").replaceChildren(...Object.entries(STATUTS_RETOUR).map(([code, libelle]) =>
    el("div", { class: code }, el("strong", {}, String(compte(code))), el("span", {}, libelle))));
}

function afficherRetours() {
  afficherBilan();
  const filtre = $("#r-filtre").value;
  const liste = retours.filter((r) => !filtre || r.statut === filtre);
  const corps = $("#t-retours");
  if (!liste.length) { corps.replaceChildren(el("tr", {}, el("td", { colspan: 5, class: "vide" }, "Aucun point pour ce filtre."))); return; }
  corps.replaceChildren(...liste.map((r) => {
    const etat = el("span", { class: "enregistre" });
    const choix = el("select", { "aria-label": `Statut du point ${r.ordre}` },
      Object.entries(STATUTS_RETOUR).map(([v, t]) => new Option(t, v)));
    choix.value = r.statut;
    const obs = el("textarea", { "aria-label": `Observation sur le point ${r.ordre}`, placeholder: "Ce qui ne va pas, ce qui manque…" });
    obs.value = r.observation ?? "";
    const tr = el("tr", { class: r.statut },
      el("td", {}, String(r.ordre)),
      el("td", {}, el("span", { class: "fonction" }, r.fonctionnalite), r.critere, r.ouTester ? el("span", { class: "ou" }, `Où : ${r.ouTester}`) : ""),
      el("td", {}, choix, etat),
      el("td", {}, obs),
      el("td", {}, r.ajouteParTesteur ? el("button", { type: "button", class: "effacer", onclick: async () => {
        if (!confirm("Supprimer ce point ?")) return;
        try { await api(`/api/retours/${r.id}`, { method: "DELETE" }); await chargerRetours(); } catch (e) { message(e.message, false); }
      } }, "Supprimer") : ""));
    const enregistrer = async () => {
      if (choix.value === r.statut && (obs.value.trim() || "") === (r.observation ?? "")) return;
      etat.textContent = "Enregistrement…";
      try {
        const maj = await api(`/api/retours/${r.id}`, { method: "PUT", body: JSON.stringify({ statut: choix.value, observation: obs.value }) });
        Object.assign(r, maj);
        tr.className = r.statut;
        etat.textContent = `Enregistré par ${maj.updatedBy ?? utilisateur()}`;
        afficherBilan();
      } catch (e) { etat.textContent = ""; message(e.message, false); }
    };
    choix.onchange = enregistrer;
    obs.onblur = enregistrer;
    return tr;
  }));
}
$("#r-filtre").onchange = afficherRetours;

$("#f-retour").onsubmit = async (ev) => {
  ev.preventDefault();
  try {
    await post("/api/retours", Object.fromEntries(new FormData(ev.target).entries()));
    message("Point ajouté à la grille.");
    ev.target.reset();
    await chargerRetours();
  } catch (e) { message(e.message, false); }
};

// Export CSV (séparateur point-virgule, BOM UTF-8 : s'ouvre directement dans Excel)
$("#r-csv").onclick = () => {
  // Une cellule qui commence par = + - @ serait exécutée comme formule par Excel : on la neutralise.
  const champ = (v) => {
    let t = String(v ?? "");
    if (/^[=+\-@\t\r]/.test(t)) t = "'" + t;
    return `"${t.replaceAll('"', '""')}"`;
  };
  const lignes = [["N°", "Fonctionnalité", "Où tester", "Ce qu'il faut vérifier", "Statut", "Observation", "Modifié par", "Modifié le"],
    ...retours.map((r) => [r.ordre, r.fonctionnalite, r.ouTester, r.critere, STATUTS_RETOUR[r.statut], r.observation, r.updatedBy, r.updatedAt])];
  const csv = "\uFEFF" + lignes.map((l) => l.map(champ).join(";")).join("\r\n");
  const lien = el("a", { href: URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" })), download: "retours-moteur-comptable.csv" });
  document.body.append(lien); lien.click(); lien.remove();
};

// ---------- Réveil du serveur ----------
// Sur l'offre gratuite de Render, le serveur s'endort après 15 minutes sans visite : le premier appel peut prendre une minute.
async function attendreServeur() {
  const bandeau = $("#reveil");
  const minuterie = setTimeout(() => { bandeau.hidden = false; }, 2500);
  for (let essai = 0; essai < 30; essai++) {
    try {
      const rep = await fetch(API + "/api/sante", { cache: "no-store" });
      if (rep.ok) break;
    } catch { /* serveur encore endormi */ }
    await new Promise((r) => setTimeout(r, 4000));
  }
  clearTimeout(minuterie);
  bandeau.hidden = true;
}

// ---------- Démarrage ----------
attendreServeur()
  .then(chargerParametrage)
  .catch((e) => message(e.message, false));
