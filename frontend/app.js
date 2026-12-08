// Front du prototype, présenté comme la maquette du lead. Le back vérifie toutes les règles ; l'écran affiche ses messages tels quels.
// Exceptions : le contrôle d'équilibre de l'éditeur de version et l'aperçu de la génération, calculés ici pour aider la saisie.
// Le moteur reste seul juge à l'envoi.
const API = window.MOTEUR_API.replace(/\/$/, "");
const $ = (s, el = document) => el.querySelector(s);
const $$ = (s, el = document) => [...el.querySelectorAll(s)];
let param = null;

// ---------- Rôle courant (traçabilité) ----------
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
  m.className = "toast" + (ok ? "" : " ko");
  m.hidden = false;
  clearTimeout(minuterie);
  minuterie = setTimeout(() => { m.hidden = true; }, ok ? 4000 : 10000);
}

// ---------- Construction d'éléments (textContent : aucune injection HTML) ----------
function el(balise, attrs = {}, ...enfants) {
  const n = document.createElement(balise);
  Object.entries(attrs).forEach(([k, v]) => {
    if (v === undefined || v === null || v === false) return;
    if (k === "class") n.className = v;
    else if (k.startsWith("on")) n[k] = v;
    else n.setAttribute(k, v === true ? "" : v);
  });
  enfants.flat().forEach((e) => n.append(e instanceof Node ? e : document.createTextNode(e ?? "")));
  return n;
}
const bouton = (texte, onclick, cls = "") => el("button", { type: "button", class: "btn " + cls, onclick }, texte);
const montant = (n) => (n == null || n === "" ? "" : Number(n).toLocaleString("fr-FR", { maximumFractionDigits: 2 }));
const LIBELLES_STATUT = {
  BROUILLON: "Brouillon", TRANSMIS: "Transmis", VERIFIE: "Vérifié", ACTIF: "Actif", EXPIRE: "Expiré",
  DESACTIVE: "Désactivé", REJETE: "Rejeté", INACTIF: "Inactif", VALIDEE: "Validée", ANNULEE: "Annulée",
};
const statut = (s) => el("span", { class: "statut " + s }, LIBELLES_STATUT[s] || s);
const dateFr = (d) => (d ? String(d).slice(0, 10).split("-").reverse().join("-") : "—");
const dateHeure = (d) => (d ? new Date(d).toLocaleString("fr-FR") : "");
const aujourdhui = () => new Date().toISOString().slice(0, 10);
const rubDe = (id) => param?.rubriques.find((r) => r.id === id);
// Rubriques récursives (décision du lead) : seul le dernier niveau porte des évènements.
const enfantsDe = (id) => param.rubriques.filter((r) => r.idParent === id);
const estFinale = (r) => !param.rubriques.some((x) => x.idParent === r.id);
function cheminRub(id) {
  const noms = [], vus = new Set();
  for (let r = rubDe(id); r && !vus.has(r.id); r = rubDe(r.idParent)) { vus.add(r.id); noms.unshift(r.libelle); }
  return noms.join(" › ");
}
// L'arbre à plat, dans l'ordre parent puis enfants, avec la profondeur.
function arbreRubriques() {
  const res = [];
  const visiter = (r, n) => { res.push([r, n]); enfantsDe(r.id).forEach((x) => visiter(x, n + 1)); };
  param.rubriques.filter((r) => !r.idParent || !rubDe(r.idParent)).forEach((r) => visiter(r, 0));
  return res;
}
// Journaux permis pour un évènement : ceux de sa rubrique et de ses rubriques parentes.
function journauxDeRubrique(id) {
  const ids = new Set(), vus = new Set();
  for (let r = rubDe(id); r && !vus.has(r.id); r = rubDe(r.idParent)) { vus.add(r.id); r.idJournaux.forEach((j) => ids.add(j)); }
  return param.journaux.filter((j) => ids.has(j.id) && j.statut === "ACTIF");
}
const journalDe = (id) => param?.journaux.find((j) => j.id === id);
const evtDe = (id) => param?.evenements.find((e) => e.id === id);
const srcDe = (id) => param?.sources.find((s) => s.id === id);
// Catalogue global des sources de valeur (demande du lead) : partagé par tous les évènements.
const sourcesActives = () => param.sources.filter((s) => s.statut === "ACTIF");
const versionsDe = (idEvt) => param.versions.filter((v) => v.idEvenement === idEvt).sort((a, b) => b.numeroVersion - a.numeroVersion);
const nbMouvements = (v) => v.definitions.reduce((n, d) => n + d.mouvements.length, 0);
const couvre = (v, d) => d >= v.dateDebutValidite && (!v.dateFinValidite || d <= v.dateFinValidite);
const versionActive = (idEvt, d) => param.versions.find((v) => v.idEvenement === idEvt && v.statut === "ACTIF" && couvre(v, d));

function table(entetes, lignes, siVide, cls = "") {
  return el("div", { class: "table-scroll " + cls }, el("table", {},
    el("thead", {}, el("tr", {}, entetes.map((t) => el("th", { class: t.startsWith("#") ? "num" : "" }, t.replace(/^#/, ""))))),
    el("tbody", {}, lignes.length ? lignes : [el("tr", {}, el("td", { colspan: entetes.length, class: "empty" }, siVide))])));
}
const ligne = (...cellules) => el("tr", {}, cellules.map((c) => (c instanceof Node && c.tagName === "TD" ? c : el("td", {}, c))));
const ligneClasse = (cls, ...c) => { const tr = ligne(...c); if (cls) tr.className = cls; return tr; };
const tdNum = (v) => el("td", { class: "num" }, v);
function remplirCorps(id, lignes, nb, siVide) {
  $("#" + id).replaceChildren(...(lignes.length ? lignes : [el("tr", {}, el("td", { colspan: nb, class: "empty" }, siVide))]));
}

// Même règle que le moteur : MONTANT, ou MONTANT * coefficient.
function coefficient(formule) {
  const f = String(formule || "MONTANT").trim().toUpperCase();
  if (f === "MONTANT") return 1;
  const m = /^MONTANT\s*\*\s*(\d+(?:[.,]\d+)?)$/.exec(f);
  const k = m ? Number(m[1].replace(",", ".")) : NaN;
  return k > 0 ? k : NaN;
}

// ---------- Navigation (menu latéral de la maquette) ----------
const PAGES = {
  accueil: ["Tableau de bord", "Vue d’ensemble"],
  rubriques: ["Paramétrage", "Rubriques"],
  comptes: ["Paramétrage", "Comptes"],
  journaux: ["Paramétrage", "Journaux"],
  sources: ["Paramétrage", "Sources de valeur"],
  setup: ["Paramétrage", "Paramétrage des évènements"],
  ecritures: ["Opérations", "Écritures comptables"],
  mouvements: ["Opérations", "Mouvements comptables"],
  retours: ["Prototype", "Donner vos retours"],
};
function allerA(page) {
  $$(".nav[data-page]").forEach((b) => b.classList.toggle("active", b.dataset.page === page));
  $$(".page").forEach((p) => { p.hidden = p.id !== page; });
  $("#eyebrow").textContent = `Moteur comptable · ${PAGES[page][0]}`;
  $("#titre").textContent = PAGES[page][1];
  if (page === "accueil" || page === "ecritures" || page === "mouvements") chargerEcritures();
  if (page === "ecritures" && !ecritureChoisie) fermerDetail();
  if (page === "retours") chargerRetours();
  window.scrollTo(0, 0);
}
$$(".nav[data-page]").forEach((b) => b.onclick = () => { ecritureChoisie = null; allerA(b.dataset.page); });
$$("[data-aller]").forEach((b) => b.onclick = () => { ecritureChoisie = null; allerA(b.dataset.aller); });

// =================== PARAMÉTRAGE ===================
async function chargerParametrage() {
  param = await api("/api/parametrage");
  remplirListes();
  afficherRubriques();
  afficherComptes();
  afficherJournaux();
  afficherSources();
  afficherVersions();
  afficherAccueil();
}

function remplirListes() {
  const vt = $("#v-type"), choixType = vt.value;
  vt.replaceChildren(new Option("Toutes les rubriques", ""),
    ...arbreRubriques().map(([r, n]) => new Option(`${"\u00a0\u00a0".repeat(n)}${r.code} — ${r.libelle}`, r.id)));
  vt.value = choixType;
}

// Le modèle du lead ne supprime pas : on active ou désactive (statut ACTIF / INACTIF).
function basculer(chemin, objet, nom) {
  const actif = objet.statut === "ACTIF";
  return bouton(actif ? "Désactiver" : "Réactiver", async () => {
    try {
      await api(chemin, { method: "PUT", body: JSON.stringify({ statut: actif ? "INACTIF" : "ACTIF" }) });
      message(`${nom} ${actif ? "désactivé" : "réactivé"}.`);
      await chargerParametrage();
    } catch (e) { message(e.message, false); }
  }, "link");
}

// Une rubrique est dans un évènement, ou dans une rubrique parente si elle est sous-rubrique.
const evtsDeRubrique = (id) => param.evenements.filter((e) => e.idRubrique === id);
// Arbre dépliable : une rubrique parente s'ouvre d'un clic (▸ / ▾) ; ses enfants restent cachés sinon.
const rubOuvertes = new Set();
function basculerRubrique(id) { rubOuvertes.has(id) ? rubOuvertes.delete(id) : rubOuvertes.add(id); afficherRubriques(); }
function toutesRubriques(ouvrir) {
  rubOuvertes.clear();
  if (ouvrir) param.rubriques.filter((r) => !estFinale(r)).forEach((r) => rubOuvertes.add(r.id));
  afficherRubriques();
}
$("#r-tout-ouvrir").onclick = () => toutesRubriques(true);
$("#r-tout-fermer").onclick = () => toutesRubriques(false);

// Menu déroulant d'actions. Position fixe : il n'est pas coupé par le défilement du tableau.
function menuActions(actions) {
  const liste = el("div", { class: "menu-liste", role: "menu" }, actions.filter(Boolean));
  const menu = el("details", { class: "menu-actions" }, el("summary", { "aria-label": "Actions" }, "Actions ▾"), liste);
  menu.ontoggle = () => {
    if (!menu.open) return;
    $$("details.menu-actions[open]").forEach((d) => { if (d !== menu) d.open = false; });
    const r = menu.querySelector("summary").getBoundingClientRect();
    liste.style.top = `${r.bottom + 4}px`;
    liste.style.left = `${Math.max(8, Math.min(r.right - 190, window.innerWidth - 198))}px`;
  };
  liste.onclick = () => { menu.open = false; };
  return menu;
}
document.addEventListener("click", (ev) => {
  $$("details.menu-actions[open]").forEach((d) => { if (!d.contains(ev.target)) d.open = false; });
});
window.addEventListener("scroll", () => $$("details.menu-actions[open]").forEach((d) => { d.open = false; }), true);

// Journaux propres en gras, journaux hérités en gris avec leur origine.
function celluleJournaux(r) {
  const herites = [...journauxHerites(r.idParent)].filter(([j]) => !r.idJournaux.includes(j));
  if (!r.idJournaux.length && !herites.length) return el("span", { class: "muted" }, "aucun");
  return el("span", { class: "journaux" },
    ...r.idJournaux.map((j) => el("b", {}, journalDe(j)?.code ?? "?")),
    ...herites.map(([j, de]) => el("span", { class: "muted", title: `Hérité de ${de.code}` }, `${journalDe(j)?.code ?? "?"} (hérité de ${de.code})`)));
}

function celluleComptes(r) {
  const propres = r.idComptes.length, herites = [...comptesHerites(r.idParent).keys()].filter((c) => !r.idComptes.includes(c)).length;
  if (!propres && !herites) return el("span", { class: "muted", title: "Aucun compte rattaché : tous les comptes sont permis" }, "tous");
  const noms = [...r.idComptes, ...comptesHerites(r.idParent).keys()].map((id) => param.comptes.find((c) => c.id === id)?.numero).filter(Boolean).join(", ");
  return el("span", { title: noms }, propres ? el("b", {}, `${propres}`) : "", propres && herites ? " + " : "",
    herites ? el("span", { class: "muted" }, `${herites} hérité${herites > 1 ? "s" : ""}`) : "");
}

function afficherRubriques() {
  const visible = (r) => { for (let p = rubDe(r.idParent); p; p = rubDe(p.idParent)) if (!rubOuvertes.has(p.id)) return false; return true; };
  remplirCorps("t-rubriques", arbreRubriques().filter(([r]) => visible(r)).map(([r, n]) => {
    const evts = evtsDeRubrique(r.id), finale = estFinale(r), ouverte = rubOuvertes.has(r.id);
    const nbEnfants = enfantsDe(r.id).length;
    const tete = finale
      ? el("span", { class: "arbre-vide" })
      : el("button", { type: "button", class: "arbre-btn", "aria-expanded": String(ouverte), "aria-label": (ouverte ? "Replier " : "Déplier ") + r.code, onclick: () => basculerRubrique(r.id) }, ouverte ? "▾" : "▸");
    const tr = ligne(
      el("span", { class: "arbre", style: `padding-left:${n * 22}px` }, tete, el("b", {}, r.code)),
      r.libelle,
      finale ? el("span", { class: "statut ACTIF" }, "Dernier niveau") : el("span", { class: "muted" }, `${nbEnfants} sous-rubrique${nbEnfants > 1 ? "s" : ""}`),
      celluleJournaux(r),
      celluleComptes(r),
      finale ? String(evts.length) : el("span", { class: "muted" }, "—"),
      statut(r.statut),
      // L'ajout reste visible sur la ligne ; le reste passe dans le menu.
      el("div", { class: "row-actions nowrap" },
        bouton("＋ Sous-rubrique", () => { rubOuvertes.add(r.id); ajouterRubrique(r); }, "tiny"),
        menuActions([
          bouton("Comptes de la rubrique", () => choisirComptes(r), "menu-item"),
          bouton("Journaux de la rubrique", () => choisirJournaux(r), "menu-item"),
          basculer(`/api/parametrage/rubriques/${r.id}/statut`, r, `Rubrique ${r.code}`)])));
    if (n) tr.classList.add("sous-ligne");
    return tr;
  }), 8, "Aucune rubrique. Ajoutez la première avec le bouton ci-dessus.");
}

function afficherComptes() {
  const utilise = (n) => param.versions.filter((v) => v.definitions.some((d) => d.mouvements.some((m) => m.compteGeneral === n)));
  remplirCorps("t-comptes", param.comptes.map((c) => {
    const vv = utilise(c.numero);
    const rr = param.rubriques.filter((r) => r.idComptes.includes(c.id));
    return ligne(el("b", {}, c.numero), c.libelle,
      rr.length ? rr.map((r) => r.code).join(", ") : el("span", { class: "muted" }, "aucune"),
      vv.length ? vv.map((v) => `${evtDe(v.idEvenement)?.code} v${v.numeroVersion}`).join(", ") : el("span", { class: "muted" }, "aucune version"),
      statut(c.statut), basculer(`/api/parametrage/comptes/${c.id}/statut`, c, `Compte ${c.numero}`));
  }), 6, "Aucun compte. Ajoutez les comptes que les versions pourront utiliser.");
}

function afficherJournaux() {
  remplirCorps("t-journaux", param.journaux.map((j) => {
    const rr = param.rubriques.filter((r) => r.idJournaux.includes(j.id));
    return ligne(el("b", {}, j.code), j.libelle,
      rr.length ? rr.map((r) => r.code).join(", ") : el("span", { class: "muted" }, "aucune rubrique"),
      statut(j.statut), basculer(`/api/parametrage/journaux/${j.id}/statut`, j, `Journal ${j.code}`));
  }), 5, "Aucun journal. Ajoutez par exemple JPL (placements), JRV (revenus), JIN (inventaire).");
}

function brancher(form, chemin, nom, avant = (x) => x, apres = () => {}) {
  form.onsubmit = async (ev) => {
    ev.preventDefault();
    try {
      const r = await post(chemin, avant(Object.fromEntries(new FormData(form).entries())));
      message(`${nom} ajouté(e).`);
      form.reset();
      apres(r);
      await chargerParametrage();
    } catch (e) { message(e.message, false); }
  };
}
// ---------- Panneau d'ajout : une explication, un exemple, puis le formulaire ----------
const champForm = (libelle, controle, aide) => el("div", { class: "field" }, el("label", {}, libelle, controle), aide ? el("small", { class: "muted" }, aide) : "");
function ouvrirFormulaire({ titre, aide, champs, chemin, nom, avant, apres }) {
  const form = el("form", {}, champs,
    el("div", { class: "toolbar", style: "justify-content:flex-end" }, bouton("Annuler", fermerFormulaire), el("button", { class: "btn primary" }, "Enregistrer")));
  brancher(form, chemin, nom, avant, (r) => { fermerFormulaire(); apres?.(r); });
  $("#tf-titre").textContent = titre;
  $("#tf-aide").replaceChildren(...aide);
  $("#tf-corps").replaceChildren(form);
  $("#tiroir-form").hidden = false;
  form.querySelector("input,select")?.focus();
}
const fermerFormulaire = () => { $("#tiroir-form").hidden = true; };
$("#fermer-form").onclick = fermerFormulaire;
$("#tiroir-form").onclick = (ev) => { if (ev.target.id === "tiroir-form") fermerFormulaire(); };

// Journaux reçus des rubriques parentes : id du journal → rubrique la plus proche qui le porte.
function journauxHerites(idParent) {
  const res = new Map(), vus = new Set();
  for (let p = rubDe(idParent); p && !vus.has(p.id); p = rubDe(p.idParent)) {
    vus.add(p.id);
    p.idJournaux.forEach((j) => { if (!res.has(j)) res.set(j, p); });
  }
  return res;
}

// Comptes reçus des rubriques parentes : id du compte → rubrique la plus proche qui le porte.
function comptesHerites(idParent) {
  const res = new Map(), vus = new Set();
  for (let p = rubDe(idParent); p && !vus.has(p.id); p = rubDe(p.idParent)) {
    vus.add(p.id);
    p.idComptes.forEach((c) => { if (!res.has(c)) res.set(c, p); });
  }
  return res;
}
// Comptes permis pour un évènement : ceux de sa rubrique et de ses parents ; tous si aucun n'est rattaché.
function comptesPermis(idRubrique) {
  const r = rubDe(idRubrique);
  const ids = new Set([...(r?.idComptes ?? []), ...comptesHerites(r?.idParent).keys()]);
  const actifs = param.comptes.filter((c) => c.statut === "ACTIF");
  return ids.size ? actifs.filter((c) => ids.has(c.id)) : actifs;
}

// Cases à cocher des comptes actifs, avec recherche (la liste peut être longue).
function casesComptes(coches, herites) {
  const actifs = param.comptes.filter((c) => c.statut === "ACTIF");
  if (!actifs.length) return [[el("small", { class: "muted" }, "Aucun compte actif : créez-les dans le menu « Comptes ».")], () => []];
  const cases = actifs.map((c) => {
    const de = herites.get(c.id);
    const input = el("input", { type: "checkbox", checked: de ? true : coches.includes(c.id), disabled: !!de });
    const label = el("label", { class: "case" + (de ? " herite" : "") }, input, ` ${c.numero} — ${c.libelle}`,
      de ? el("span", { class: "muted" }, ` · hérité de ${de.code}`) : "");
    return [c, input, de, label];
  });
  const filtre = el("input", { type: "search", placeholder: "Rechercher un compte (numéro ou libellé)", "aria-label": "Rechercher un compte",
    oninput: () => { const q = filtre.value.toLowerCase(); cases.forEach(([c, , , l]) => { l.hidden = q && !`${c.numero} ${c.libelle}`.toLowerCase().includes(q); }); } });
  return [[filtre, el("div", { class: "cases defile" }, cases.map(([, , , l]) => l))],
    () => cases.filter(([, i, de]) => i.checked && !de).map(([c]) => c.id)];
}

function choisirComptes(r) {
  const [elements, coches] = casesComptes(r.idComptes, comptesHerites(r.idParent));
  const form = el("form", {}, ...elements,
    el("div", { class: "toolbar", style: "justify-content:flex-end" }, bouton("Annuler", fermerFormulaire), el("button", { class: "btn primary" }, "Enregistrer")));
  form.onsubmit = async (ev) => {
    ev.preventDefault();
    try {
      await api(`/api/parametrage/rubriques/${r.id}/comptes`, { method: "PUT", body: JSON.stringify({ idComptes: coches() }) });
      message(`Comptes de ${r.code} enregistrés.`); fermerFormulaire(); await chargerParametrage();
    } catch (e) { message(e.message, false); }
  };
  $("#tf-titre").textContent = `Comptes · ${r.code}`;
  $("#tf-aide").replaceChildren("Les lignes des versions de cette rubrique ne proposeront que ces comptes. Les sous-rubriques les reçoivent (grisés quand ils viennent d’un parent) et peuvent en ajouter. Sans aucun compte rattaché dans la chaîne, tous les comptes restent permis.");
  $("#tf-corps").replaceChildren(form);
  $("#tiroir-form").hidden = false;
}

// Cases à cocher des journaux actifs. Un journal hérité apparaît coché et grisé : il vient du parent.
function casesJournaux(coches, herites = new Map()) {
  const actifs = param.journaux.filter((j) => j.statut === "ACTIF");
  if (!actifs.length) return [[el("small", { class: "muted" }, "Aucun journal actif : créez-les dans le menu « Journaux ».")], () => []];
  const cases = actifs.map((j) => {
    const de = herites.get(j.id);
    return [j, el("input", { type: "checkbox", checked: de ? true : coches.includes(j.id), disabled: !!de }), de];
  });
  return [cases.map(([j, c, de]) => el("label", { class: "case" + (de ? " herite" : "") }, c, ` ${j.code} — ${j.libelle}`,
      de ? el("span", { class: "muted" }, ` · hérité de ${de.code}`) : "")),
    () => cases.filter(([, c, de]) => c.checked && !de).map(([j]) => j.id)];
}

function ajouterRubrique(parent = null) {
  const [cases, coches] = casesJournaux([], parent ? journauxHerites(parent.id) : new Map());
  ouvrirFormulaire({ titre: parent ? `Ajouter · Sous-rubrique de ${parent.code}` : "Ajouter · Rubrique", nom: "Rubrique", chemin: "/api/parametrage/rubriques",
    aide: [el("b", {}, "Une rubrique classe les évènements, sur autant de niveaux que nécessaire. "),
      "Exemple : Valeur d’acquisition › Valeur d’acquisition d’obligations › Obligations d’État. ",
      el("b", {}, "Seul le dernier niveau reçoit des évènements"), " : c’est lui qui sert au paramétrage. ",
      parent ? `Parent : ${cheminRub(parent.id)}.` : "Laissez sans parent pour un premier niveau.",
      ...(parent && evtsDeRubrique(parent.id).length ? [el("p", { class: "avis" },
        `${parent.code} porte ${evtsDeRubrique(parent.id).length} évènement(s) (${evtsDeRubrique(parent.id).map((e) => e.code).join(", ")}). `,
        "Ils descendront dans cette nouvelle sous-rubrique, qui devient le dernier niveau. Leurs versions ne changent pas.")] : [])],
    champs: [champForm("Code *", el("input", { name: "code", placeholder: parent ? parent.code + "_OBL" : "VAL_ACQ", required: true, maxlength: 40 }), "Court, en majuscules. Lettres, chiffres et _ ."),
      champForm("Libellé *", el("input", { name: "libelle", placeholder: "Valeur d’acquisition", required: true })),
      champForm("Description", el("input", { name: "description", placeholder: "facultatif" })),
      champForm("Journaux où elle apparaît", el("div", { class: "cases" }, cases), parent ? "Les journaux grisés viennent des rubriques parentes. Cochez seulement ceux en plus." : "Les sous-rubriques recevront ces journaux automatiquement.")],
    avant: (d) => ({ ...d, idParent: parent?.id ?? null, idJournaux: coches() }) });
}
$("#b-nouvelle-rubrique").onclick = () => ajouterRubrique();

function choisirJournaux(r) {
  const [cases, coches] = casesJournaux(r.idJournaux, journauxHerites(r.idParent));
  const form = el("form", {}, el("div", { class: "cases" }, cases),
    el("div", { class: "toolbar", style: "justify-content:flex-end" }, bouton("Annuler", fermerFormulaire), el("button", { class: "btn primary" }, "Enregistrer")));
  form.onsubmit = async (ev) => {
    ev.preventDefault();
    try {
      await api(`/api/parametrage/rubriques/${r.id}/journaux`, { method: "PUT", body: JSON.stringify({ idJournaux: coches() }) });
      message(`Journaux de ${r.code} enregistrés.`); fermerFormulaire(); await chargerParametrage();
    } catch (e) { message(e.message, false); }
  };
  $("#tf-titre").textContent = `Journaux · ${r.code}`;
  $("#tf-aide").replaceChildren("Une sous-rubrique reçoit les journaux de ses parents (grisés ci-dessous). Cochez seulement les journaux en plus. Le plus simple : définir les journaux au premier niveau.");
  $("#tf-corps").replaceChildren(form);
  $("#tiroir-form").hidden = false;
}

function ajouterCompte() {
  ouvrirFormulaire({ titre: "Ajouter · Compte", nom: "Compte", chemin: "/api/parametrage/comptes",
    aide: ["Le référentiel des comptes. Les versions choisissent librement leurs comptes dans cette liste : pas de compte saisi à la main, pas de faute de frappe."],
    champs: [champForm("Numéro *", el("input", { name: "numero", placeholder: "2745", required: true, maxlength: 40 }), "Chiffres (et lettres si besoin)."),
      champForm("Libellé *", el("input", { name: "libelle", placeholder: "Titres souverains", required: true }))] });
}
$("#b-nouveau-compte").onclick = ajouterCompte;

function ajouterJournal() {
  ouvrirFormulaire({ titre: "Ajouter · Journal", nom: "Journal", chemin: "/api/parametrage/journaux",
    aide: ["Le journal où l’écriture est rangée : JPL (placements), JRV (revenus), JIN (inventaire), SIT (situation)… On le rattache ensuite aux rubriques."],
    champs: [champForm("Code *", el("input", { name: "code", placeholder: "JPL", required: true, maxlength: 20 })),
      champForm("Libellé *", el("input", { name: "libelle", placeholder: "Journal des placements", required: true }))] });
}
$("#b-nouveau-journal").onclick = ajouterJournal;

function ajouterEvenement() {
  const actifs = param.rubriques.filter((r) => r.statut === "ACTIF" && estFinale(r));
  if (!actifs.length) { message("Créez d’abord une rubrique (menu « Rubriques »).", false); return; }
  const filtre = $("#v-type").value;
  const type = el("select", { name: "idRubrique", required: true }, actifs.map((r) => new Option(cheminRub(r.id), r.id)));
  if (filtre && actifs.some((r) => String(r.id) === filtre)) type.value = filtre;
  ouvrirFormulaire({ titre: "Ajouter · Évènement", nom: "Évènement", chemin: "/api/parametrage/evenements",
    aide: [el("b", {}, "Un évènement se crée une seule fois. "), "C’est le fait que l’application envoie au moteur, par exemple « Décaissement d’un tirage ». ",
      "Les comptes ne se saisissent pas ici : ils iront dans une ", el("b", {}, "version"), ", à l’étape suivante. Quand les comptes changeront, vous créerez une nouvelle version, pas un nouvel évènement."],
    champs: [champForm("Rubrique (dernier niveau) *", type, "Seules les rubriques du dernier niveau sont proposées."),
      champForm("Code *", el("input", { name: "code", placeholder: "DEC_TIR", required: true, maxlength: 60 }), "Le code que l’application source enverra au moteur."),
      champForm("Libellé *", el("input", { name: "libelle", placeholder: "Décaissement d’un tirage", required: true }))],
    avant: (d) => ({ ...d, idRubrique: Number(d.idRubrique) }),
    apres: (e) => { vEvt = e.id; vMode = "liste"; $("#v-type").value = ""; message(`Évènement ${e.code} créé. Étape suivante : ses sources de valeur.`); } });
}
$("#b-nouvel-evenement").onclick = ajouterEvenement;

function ajouterSource() {
  ouvrirFormulaire({ titre: "Ajouter · Source de valeur", nom: "Source de valeur", chemin: "/api/parametrage/sources",
    aide: ["Une source de valeur est un montant nommé, par exemple TIRAGE (montant du tirage), COMMISSIONS, INTERETS. ",
      el("b", {}, "Le catalogue est commun à tous les évènements : "), "on crée la source une fois, puis chaque version la choisit pour ses lignes. ",
      "L’application source envoie le montant sous ce code."],
    champs: [champForm("Code *", el("input", { name: "code", placeholder: "TIRAGE", required: true, maxlength: 80 }), "Le nom du montant que l’application enverra."),
      champForm("Libellé *", el("input", { name: "libelle", placeholder: "Montant du tirage", required: true }), "Ce que le comptable voit à l’écran."),
      champForm("Description", el("input", { name: "description", placeholder: "facultatif" }))] });
}

$("#b-nouvelle-source").onclick = () => ajouterSource();
function afficherSources() {
  const utilisations = (id) => param.versions.filter((v) => v.definitions.some((d) => d.mouvements.some((m) => m.idSourceValeur === id)));
  remplirCorps("t-sources", param.sources.map((s) => {
    const vv = utilisations(s.id);
    return ligne(el("b", {}, s.code), s.libelle,
      vv.length ? vv.map((v) => `${evtDe(v.idEvenement)?.code} v${v.numeroVersion}`).join(", ") : el("span", { class: "muted" }, "aucune version"),
      statut(s.statut), basculer(`/api/parametrage/sources/${s.id}/statut`, s, `Source ${s.code}`));
  }), 5, "Aucune source. Créez les montants que les applications enverront (ex. TIRAGE, COMMISSIONS).");
}

// Lexique de l'écran, masquable
try { if (localStorage.getItem("lexique") === "masque") $("#lexique").hidden = true; } catch { /* stockage indisponible */ }
$("#masquer-lexique").onclick = () => { $("#lexique").hidden = true; ecrireStockage("lexique", "masque"); };

// ---------- Évènements & schémas : un seul écran, comme la maquette ----------
let vEvt = null;          // évènement choisi
let vMode = "liste";      // liste | detail | edition
let vVersion = null;      // version consultée
let brouillon = null;     // version en cours de saisie
let replie = {};          // sections repliées du détail
const DEVISES = ["XOF", "DTS", "EUR", "USD"];

$("#v-type").onchange = () => { vMode = "liste"; afficherVersions(); };

function afficherVersions() {
  const filtre = $("#v-type").value;
  const dans = (idR) => { for (let r = rubDe(idR); r; r = rubDe(r.idParent)) if (String(r.id) === filtre) return true; return false; };
  const evts = param.evenements.filter((e) => !filtre || dans(e.idRubrique));
  if (!evts.some((e) => e.id === vEvt)) { vEvt = evts[0]?.id ?? null; vMode = "liste"; }
  $("#v-evenements").replaceChildren(...(evts.length ? evts.map((e) => {
    const n = versionsDe(e.id).length;
    return el("button", { type: "button", class: "item" + (e.id === vEvt ? " active" : ""), onclick: () => { vEvt = e.id; vMode = "liste"; brouillon = null; afficherVersions(); } },
      el("div", { class: "event-title" }, el("b", {}, e.libelle), el("span", { class: "side-event-count" }, `${n} version${n > 1 ? "s" : ""}`)),
      el("div", { class: "event-code" }, `${e.code}.${cheminRub(e.idRubrique)}`, e.statut === "INACTIF" ? " · inactif" : ""));
  }) : [el("div", { class: "empty" }, "Aucun évènement pour ce filtre")]));
  const zone = $("#v-contenu");
  if (!vEvt) { zone.replaceChildren(el("div", { class: "version-panel empty" }, "Sélectionner un évènement, ou créez-en un avec « ＋ Évènement ».")); return; }
  if (vMode === "edition") zone.replaceChildren(editeur());
  else if (vMode === "detail" && param.versions.some((v) => v.id === vVersion)) zone.replaceChildren(detailVersion(param.versions.find((v) => v.id === vVersion)));
  else zone.replaceChildren(parcours(), listeVersions());
}

// Où en est l'évènement choisi : ce qui est fait, ce qui reste à faire.
function parcours() {
  const e = evtDe(vEvt);
  const vv = versionsDe(e.id);
  const active = versionActive(e.id, aujourdhui());
  const enCours = vv.find((v) => ["BROUILLON", "TRANSMIS", "VERIFIE", "REJETE"].includes(v.statut));
  const ATTENTE = { BROUILLON: "à transmettre", TRANSMIS: "à vérifier", VERIFIE: "à activer", REJETE: "rejetée, à corriger" };
  const etape = (n, titre, fait, detail, action) => el("li", { class: "etape-parcours" + (fait ? " fait" : "") },
    el("span", { class: "setup-num" }, fait ? "✓" : String(n)), el("div", {}, el("b", {}, titre), el("div", { class: "small muted" }, detail)), action || "");
  return el("ol", { class: "parcours" },
    etape(1, "Évènement", e.statut === "ACTIF", `${e.code} · ${rubDe(e.idRubrique)?.code ?? ""}` + (e.statut === "ACTIF" ? "" : " · inactif : il ne génère plus"),
      (() => { const b = basculer(`/api/parametrage/evenements/${e.id}/statut`, e, `Évènement ${e.code}`); b.textContent += " l’évènement"; b.classList.add("tiny"); return b; })()),
    etape(2, "Version active", !!active,
      active ? `v${active.numeroVersion} depuis le ${dateFr(active.dateDebutValidite)}` + (enCours ? ` · v${enCours.numeroVersion} ${ATTENTE[enCours.statut]}` : "")
        : enCours ? `v${enCours.numeroVersion} ${ATTENTE[enCours.statut]}` : "Aucune : créez la règle comptable",
      enCours ? bouton("Ouvrir", () => { vVersion = enCours.id; vMode = "detail"; afficherVersions(); }, "tiny")
        : active ? "" : bouton("＋ Version", () => nouveauBrouillon(), "tiny primary")),
    etape(3, "Générer", false, active ? "Prêt : le moteur peut produire des écritures" : "Possible dès qu’une version est active",
      active && e.statut === "ACTIF" ? bouton("Générer une écriture", () => ouvrirTiroir(e.code), "tiny") : ""));
}

function listeVersions() {
  const e = evtDe(vEvt);
  const vv = versionsDe(vEvt);
  return el("div", { class: "version-panel" },
    el("div", { class: "panel-head" }, el("div", {}, el("b", { class: "page-title" }, `Versions · ${e.libelle}`),
      el("div", { class: "small muted" }, "Chaque version est la règle comptable valable à partir d’une date. Nouvelle règle = nouvelle version ; les anciennes restent pour l’historique.")),
      bouton("＋ Nouvelle version", () => nouveauBrouillon(), "primary")),
    table(["Version", "Validité", "État", "Écritures / mouvements", ""], vv.map((v) => ligne(
      `v${v.numeroVersion}`,
      `${dateFr(v.dateDebutValidite)} → ${v.dateFinValidite ? dateFr(v.dateFinValidite) : "Sans fin"}`,
      statut(v.statut),
      `${v.definitions.length} écriture(s) · ${nbMouvements(v)} mouvement(s)`,
      bouton("Consulter", () => { vVersion = v.id; vMode = "detail"; replie = {}; afficherVersions(); }, "tiny"))),
    "Aucune version. Sans version active, l’évènement ne produit pas d’écriture."));
}

const ETAPES = [["BROUILLON", "Brouillon"], ["TRANSMIS", "Transmis"], ["VERIFIE", "Vérifié"], ["ACTIF", "Actif"], ["FIN", "Expiré / désactivé"]];
// cible(i) : { action, titre } pour l'étape i, ou { titre } si elle n'est pas cliquable. agir(action) exécute.
function frise(s, cible, agir, raison) {
  if (s === "REJETE") return el("div", { class: "work-strip rejet" }, "Version rejetée : remettez-la en brouillon pour la corriger.");
  let idx = s === "EXPIRE" || s === "DESACTIVE" ? 4 : ETAPES.findIndex(([c]) => c === s);
  if (idx < 0) idx = 0;
  const bande = el("ol", { class: "work-strip" }, ETAPES.map(([, l], i) => {
    const contenu = [el("div", { class: "work-dot" }, i <= idx ? "✓" : String(i + 1)), el("span", {}, l)];
    const c = cible(i, idx);
    return el("li", { class: "work-step" + (i < idx ? " done" : "") + (i === idx ? " current" : "") },
      c?.action ? el("button", { type: "button", class: "work-clic" + (i > idx ? " avant" : ""), title: c.titre, "aria-label": c.titre, onclick: () => agir(c.action) }, contenu)
        : el("div", { class: "work-fixe", title: c?.titre ?? "" }, contenu));
  }));
  return el("div", {}, bande, el("div", { class: "retour-ligne small muted" }, raison));
}

const FAIT = { TRANSMETTRE: "transmise au comptable", VERIFIER: "vérifiée", REJETER: "rejetée", ACTIVER: "activée : elle produit désormais les écritures",
  EXPIRER: "expirée", DESACTIVER: "désactivée", REMETTRE_EN_BROUILLON: "remise en brouillon : modifiez-la puis transmettez-la de nouveau",
  REVENIR_TRANSMIS: "revenue à l’étape Transmis : elle attend de nouveau la vérification", REVENIR_VERIFIE: "revenue à l’étape Vérifié : elle attend de nouveau l’activation" };
// Ce que fait un clic sur une étape de la frise : avancer d'une étape, ou revenir à une étape passée.
const AVANCER = ["TRANSMETTRE", "VERIFIER", "ACTIVER", "EXPIRER"];
const REVENIR = ["REMETTRE_EN_BROUILLON", "REVENIR_TRANSMIS", "REVENIR_VERIFIE"];
const CONFIRMER = {
  REMETTRE_EN_BROUILLON: "Revenir en brouillon pour corriger ?\n\nLa version cesse de s’appliquer jusqu’à ce qu’elle repasse par le circuit.",
  REVENIR_TRANSMIS: "Revenir à l’étape Transmis ?\n\nLa version devra de nouveau être vérifiée puis activée.",
  REVENIR_VERIFIE: "Revenir à l’étape Vérifié ?\n\nLa version cesse de s’appliquer jusqu’à sa nouvelle activation.",
};
const PROCHAINE = {
  BROUILLON: "Étape suivante : le gestionnaire transmet la version au comptable pour vérification.",
  TRANSMIS: "Étape suivante : le comptable vérifie les comptes, ou rejette avec un commentaire.",
  VERIFIE: "Étape suivante : activer. Seule une version active produit des écritures.",
  ACTIF: "Version appliquée. Pour changer la règle, créez une nouvelle version.",
  REJETE: "Remettez-la en brouillon pour la corriger.",
};
const ACTIONS = {
  BROUILLON: [["TRANSMETTRE", "Transmettre pour vérification"]],
  TRANSMIS: [["VERIFIER", "Vérifier"], ["REJETER", "Rejeter"], ["REMETTRE_EN_BROUILLON", "Retirer pour correction"]],
  VERIFIE: [["ACTIVER", "Activer"], ["REJETER", "Rejeter"], ["REMETTRE_EN_BROUILLON", "Retirer pour correction"]],
  ACTIF: [["EXPIRER", "Expirer"], ["DESACTIVER", "Désactiver"]],
  REJETE: [["REMETTRE_EN_BROUILLON", "Remettre en brouillon"]],
};

function section(cle, titre, contenu) {
  return [el("button", { type: "button", class: "acc-head", "aria-expanded": String(!replie[cle]), onclick: () => { replie[cle] = !replie[cle]; afficherVersions(); } },
    titre, el("span", {}, replie[cle] ? "›" : "⌄")), replie[cle] ? "" : contenu];
}

function detailVersion(v) {
  const e = evtDe(v.idEvenement);
  const commentaire = el("textarea", { "aria-label": "Commentaire", placeholder: "Commentaire de l’étape (obligatoire pour un rejet)" });
  const histo = el("ol", { class: "history-line" }, el("li", { class: "history-event" }, "Chargement…"));
  const nbEtapes = el("span", { class: "readonly-badge" }, "…");
  api(`/api/parametrage/versions/${v.id}/historique`).then((h) => {
    nbEtapes.textContent = `${h.length} étape${h.length > 1 ? "s" : ""}`;
    histo.replaceChildren(...h.slice().reverse().map((x) => el("li", { class: "history-event" },
      el("b", {}, x.action),
      el("small", {}, `${x.effectuePar} · ${dateHeure(x.dateAction)}`,
        x.statutAvant && x.statutAvant !== x.statutApres ? ` · ${LIBELLES_STATUT[x.statutAvant]} → ${LIBELLES_STATUT[x.statutApres]}` : ""),
      x.commentaire ? el("q", {}, x.commentaire) : "")));
  }).catch((err) => histo.replaceChildren(el("li", {}, err.message)));

  // Une version active qui commence avant celle-ci : à l'activation, elle peut s'arrêter la veille (relais sans trou).
  const veille = (() => { const d = new Date(v.dateDebutValidite + "T00:00:00Z"); d.setUTCDate(d.getUTCDate() - 1); return d.toISOString().slice(0, 10); })();
  const precedente = v.statut === "VERIFIE" ? param.versions.find((x) => x.idEvenement === v.idEvenement && x.id !== v.id && x.statut === "ACTIF"
    && x.dateDebutValidite < v.dateDebutValidite && (!x.dateFinValidite || x.dateFinValidite >= v.dateDebutValidite)) : null;
  const nbEcritures = ecritures.filter((x) => x.idEvenementVersion === v.id).length;
  const actions = [...(ACTIONS[v.statut] || []), ...(v.statut === "ACTIF" && nbEcritures === 0 ? [["REMETTRE_EN_BROUILLON", "Remettre en brouillon pour corriger"]] : [])];
  const executer = async (action) => {
    if (CONFIRMER[action] && !confirm(`Version ${v.numeroVersion} : ${CONFIRMER[action]}`)) return;
    if (action === "EXPIRER" && !confirm(`Expirer la version ${v.numeroVersion} ?\n\nElle cesse de s’appliquer après le ${dateFr(v.dateFinValidite ?? aujourdhui())}. `
      + "Les opérations datées après seront refusées tant qu’aucune autre version n’est active.\n\nPour changer de règle, préférez « Nouvelle version » : l’ancienne s’arrêtera d’elle-même la veille.")) return;
    if (action === "DESACTIVER" && !confirm(`Désactiver la version ${v.numeroVersion} ?\n\nElle ne produira plus aucune écriture, même pour ses dates passées. C’est définitif.`)) return;
    try {
      await post(`/api/parametrage/versions/${v.id}/transition`, { action, commentaire: commentaire.value, utilisateur: utilisateur(),
        cloturerPrecedente: action === "ACTIVER" && !!precedente });
      message(`Version ${v.numeroVersion} ${FAIT[action]}.`);
      await chargerParametrage();
      if (action === "REMETTRE_EN_BROUILLON") { const maj = param.versions.find((x) => x.id === v.id); if (maj) modifierBrouillon(maj); }
    } catch (err) { message(err.message, false); }
  };
  const transitions = actions.map(([action, libelle]) => bouton(
    action === "ACTIVER" && precedente ? `Activer · la v${precedente.numeroVersion} s’arrête le ${dateFr(veille)}` : libelle, () => executer(action), action === "REJETER" || action === "DESACTIVER" ? "tiny red" : action === "EXPIRER" || action === "REMETTRE_EN_BROUILLON" ? "tiny" : "tiny primary"));
  const champFin = el("input", { type: "date", value: v.dateFinValidite ?? "", "aria-label": "Date de fin de validité" });
  const dateFin = v.statut === "ACTIF" ? el("div", { class: "date-fin" },
    el("label", {}, "Date de fin de validité", champFin),
    bouton("Enregistrer la date de fin", async () => {
      try {
        await api(`/api/parametrage/versions/${v.id}/date-fin`, { method: "PUT",
          body: JSON.stringify({ dateFin: champFin.value || null, commentaire: commentaire.value, utilisateur: utilisateur() }) });
        message(champFin.value ? `Version ${v.numeroVersion} : appliquée jusqu’au ${dateFr(champFin.value)} inclus.` : `Version ${v.numeroVersion} : sans date de fin.`);
        await chargerParametrage();
      } catch (err) { message(err.message, false); }
    }, "tiny"),
    el("span", { class: "small muted" }, "Vide = sans fin. Elle ne peut pas être avant une écriture déjà produite.")) : "";
  const outils = [];
  if (v.statut === "BROUILLON") {
    outils.push(bouton("Modifier", () => modifierBrouillon(v), "tiny"), bouton("Supprimer", async () => {
      if (!confirm(`Supprimer le brouillon v${v.numeroVersion} ?`)) return;
      try { await api(`/api/parametrage/versions/${v.id}`, { method: "DELETE" }); message("Brouillon supprimé."); vMode = "liste"; await chargerParametrage(); }
      catch (err) { message(err.message, false); }
    }, "tiny red"));
  }
  if (["ACTIF", "EXPIRE", "DESACTIVE"].includes(v.statut)) {
    outils.push(bouton("＋ Nouvelle version à partir de celle-ci", () => nouvelleVersionDepuis(v), "tiny primary"));
  }
  const meta = el("dl", { class: "meta-grid" }, [
    ["Code évènement", e.code], ["Libellé", e.libelle],
    ["Rubrique", cheminRub(e.idRubrique)], ["Créée par", v.creePar ?? "—"],
    ["Début de validité", dateFr(v.dateDebutValidite)], ["Fin de validité", v.dateFinValidite ? dateFr(v.dateFinValidite) : "Sans date de fin"],
    ...(v.commentaire ? [["Commentaire", v.commentaire]] : []),
  ].map(([t, d]) => el("div", {}, el("dt", { class: "meta-name" }, t), el("dd", { class: "meta-value" }, d))));
  const definitions = v.definitions.length ? v.definitions.flatMap((d, i) => section("def" + i, `Écriture ${i + 1}${d.libelle && d.libelle !== `Écriture ${i + 1}` ? ` · ${d.libelle}` : ""}${d.idJournal ? ` · journal ${journalDe(d.idJournal)?.code ?? "?"}` : ""} — ${d.mouvements.length} mouvements`,
    table(["N°", "Compte", "Sens", "Source du montant", "Formule", "Devise"], d.mouvements.map((m) => ligne(
      String(m.numeroLigne), el("b", {}, m.compteGeneral), el("span", { class: "sens-" + m.sens }, m.sens === "D" ? "Débit" : "Crédit"),
      srcDe(m.idSourceValeur)?.libelle ?? "?", m.formule, m.codeDevise)), ""))) : [el("div", { class: "empty" }, "Aucune écriture définie")];

  return el("div", {},
    el("div", { class: "between", style: "flex-wrap:wrap" },
      el("div", { class: "page-title" }, `${e.libelle} · ${cheminRub(e.idRubrique)} · Version ${v.numeroVersion}`),
      el("div", { class: "row-actions" }, statut(v.statut), ...outils, bouton("← Versions", () => { vMode = "liste"; afficherVersions(); }, "tiny"))),
    frise(v.statut, (i, idx) => {
      const fige = v.statut === "ACTIF" && nbEcritures > 0;
      if (i === idx) return { titre: "Étape actuelle" };
      if (i === idx + 1 && idx < 4) {
        return { action: AVANCER[idx], titre: ["Transmettre pour vérification", "Vérifier", precedente ? `Activer (la v${precedente.numeroVersion} s’arrête le ${dateFr(veille)})` : "Activer", "Expirer"][idx] };
      }
      if (i < idx && idx <= 3 && !fige) return { action: REVENIR[i], titre: ["Revenir en brouillon pour corriger", "Revenir à l’étape Transmis", "Revenir à l’étape Vérifié"][i] };
      if (i > idx + 1) return { titre: `Faites d’abord l’étape « ${ETAPES[idx + 1][1]} »` };
      return { titre: fige ? "Version déjà utilisée : elle ne revient plus en arrière" : "" };
    }, executer,
      v.statut === "BROUILLON" ? "Cliquez sur « Transmis » pour transmettre la version."
        : v.statut === "ACTIF" && nbEcritures > 0 ? `Retour en arrière impossible : cette version a déjà produit ${nbEcritures} écriture(s). Utilisez « ＋ Nouvelle version à partir de celle-ci ».`
          : ["EXPIRE", "DESACTIVE"].includes(v.statut) ? "Version terminée : elle ne revient plus en arrière. Utilisez « ＋ Nouvelle version à partir de celle-ci »."
            : "Cliquez sur une étape : la suivante pour avancer, une précédente pour revenir en arrière."),
    el("div", { class: "detail-columns" },
      el("div", {},
        transitions.length ? el("div", { class: "circuit" }, el("b", { class: "small" }, "Circuit de validation"),
          el("div", { class: "small muted" }, PROCHAINE[v.statut] ?? ""),
          v.statut === "ACTIF" ? el("ul", { class: "choix-actif small" },
            nbEcritures === 0
              ? el("li", {}, el("b", {}, "Corriger une erreur : "), "« Remettre en brouillon pour corriger ». Possible tant que la version n’a produit aucune écriture ; elle repasse ensuite par le circuit.")
              : el("li", {}, el("b", {}, "Corriger : "), `impossible, elle a déjà produit ${nbEcritures} écriture(s). Créez une nouvelle version.`),
            el("li", {}, el("b", {}, "Changer les comptes à partir d’une date : "), "« ＋ Nouvelle version à partir de celle-ci » (en haut). Elle reprend ces lignes ; à son activation, celle-ci s’arrête la veille."),
            el("li", {}, el("b", {}, "Limiter la période : "), "fixez une date de fin ci-dessous."),
            el("li", {}, el("b", {}, "Expirer : "), "la règle s’arrête aujourd’hui sans remplaçante. Les opérations datées après seront refusées."),
            el("li", {}, el("b", {}, "Désactiver : "), "la règle ne produit plus rien, même pour ses dates passées (version saisie par erreur).")) : "",
          precedente ? el("div", { class: "small", style: "margin:6px 0" }, `La version ${precedente.numeroVersion} est active sur la même période. En activant, elle reste appliquée jusqu’au ${dateFr(veille)} inclus, puis la version ${v.numeroVersion} prend le relais : pas de trou, et les opérations antérieures gardent leur règle.`) : "",
          commentaire, el("div", { class: "row-actions" }, transitions), dateFin)
          : el("div", { class: "hint" }, "Cette version est terminée : elle reste consultable avec ses écritures."),
        ...section("meta", "Informations de la version", meta),
        ...definitions),
      el("aside", { class: "history-card" },
        el("div", { class: "history-title" }, el("span", {}, "◷  Historique"), nbEtapes), histo)));
}

// ---------- Éditeur de version (brouillon) ----------
function ligneVide(sens) {
  const s = sourcesActives()[0];
  return { compteGeneral: "", sens, idSourceValeur: s?.id ?? null, formule: "MONTANT", codeDevise: "XOF" };
}
function nouveauBrouillon() {
  if (!sourcesActives().length) {
    message("Le catalogue des sources est vide : créez d’abord une source (menu « Sources de valeur »). Chaque ligne d’écriture y prend son montant.", false);
    return;
  }
  const derniere = versionsDe(vEvt)[0];
  brouillon = { id: null, numero: (derniere?.numeroVersion ?? 0) + 1, debut: aujourdhui(), fin: "", commentaire: "",
    definitions: [{ libelle: "Écriture 1", mouvements: [ligneVide("D"), ligneVide("C")] }] };
  vMode = "edition";
  afficherVersions();
}
// Nouvelle version qui reprend les lignes d'une version existante : on ne change que ce qui doit changer.
function nouvelleVersionDepuis(v) {
  vEvt = v.idEvenement;
  const derniere = versionsDe(vEvt)[0];
  brouillon = { id: null, numero: (derniere?.numeroVersion ?? 0) + 1, debut: aujourdhui(), fin: "", commentaire: `Reprise de la version ${v.numeroVersion}`,
    definitions: v.definitions.map((d) => ({ libelle: d.libelle, idJournal: d.idJournal ?? null, mouvements: d.mouvements.map((m) => ({
      compteGeneral: m.compteGeneral, sens: m.sens, idSourceValeur: m.idSourceValeur, formule: m.formule, codeDevise: m.codeDevise })) })) };
  vMode = "edition";
  afficherVersions();
  message(`Version ${brouillon.numero} préparée à partir de la version ${v.numeroVersion} : modifiez les lignes et la date de début, puis enregistrez.`);
}
function modifierBrouillon(v) {
  brouillon = { id: v.id, numero: v.numeroVersion, debut: v.dateDebutValidite, fin: v.dateFinValidite ?? "", commentaire: v.commentaire ?? "",
    definitions: v.definitions.map((d) => ({ libelle: d.libelle, idJournal: d.idJournal ?? null, mouvements: d.mouvements.map((m) => ({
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
    : [true, "Équilibrée : chaque source est reprise autant au débit qu’au crédit."];
}

function editeur() {
  const e = evtDe(vEvt);
  const sources = sourcesActives();
  // Comptes du référentiel (choix libre, décision du lead) ; un compte déjà présent mais inactif reste affiché.
  const comptes = comptesPermis(e.idRubrique).map((c) => [c.numero, `${c.numero} — ${c.libelle}`]);
  const journaux = journauxDeRubrique(e.idRubrique);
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
  const choixJournal = (d) => {
    const s = el("select", { "aria-label": "Journal de l’écriture" }, new Option("— aucun —", ""), ...journaux.map((j) => new Option(`${j.code} — ${j.libelle}`, j.id)));
    s.value = d.idJournal ?? "";
    s.onchange = () => { d.idJournal = s.value ? Number(s.value) : null; };
    return s;
  };
  const choixCompte = (m) => {
    const opts = [["", "— choisir —"], ...comptes];
    if (m.compteGeneral && !comptes.some(([n]) => n === m.compteGeneral)) opts.push([m.compteGeneral, `${m.compteGeneral} (inactif ou inconnu)`]);
    return choix(m, "compteGeneral", opts, { "aria-label": "Compte général", required: true });
  };
  const controles = [];
  const majControles = () => controles.forEach(([d, p]) => { const [ok, t] = controleDefinition(d); p.className = "controle " + (ok ? "ok" : "ko"); p.textContent = t; });

  const blocs = brouillon.definitions.map((d, di) => {
    const p = el("p", { class: "controle", "aria-live": "polite" });
    controles.push([d, p]);
    return el("div", { class: "editor-box" },
      el("div", { class: "editor-box-head" },
        el("label", {}, `Libellé de l’écriture ${di + 1}`, champ(d, "libelle", {})),
        el("label", {}, "Journal", journaux.length
          ? choixJournal(d)
          : el("small", { class: "muted" }, "aucun journal rattaché à la rubrique")),
        el("div", { class: "row-actions" },
          bouton("＋ Mouvement", () => { d.mouvements.push(ligneVide(d.mouvements.at(-1)?.sens === "D" ? "C" : "D")); redessiner(); }, "tiny"),
          brouillon.definitions.length > 1 ? bouton("Supprimer l’écriture", () => { brouillon.definitions.splice(di, 1); redessiner(); }, "tiny red") : "")),
      table(["N°", "Compte", "Sens", "Valeur / source", "Formule", "Devise", ""], d.mouvements.map((m, mi) => ligne(
        String(mi + 1),
        comptes.length ? choixCompte(m) : el("span", { class: "manque" }, "Aucun compte : menu « Comptes »"),
        choix(m, "sens", [["D", "Débit"], ["C", "Crédit"]], { "aria-label": "Sens" }),
        sources.length ? choix(m, "idSourceValeur", sources.map((s) => [s.id, s.libelle]), { "aria-label": "Source du montant" }, true)
          : el("span", { class: "manque" }, "Catalogue vide : « ＋ Nouvelle source »"),
        champ(m, "formule", { "aria-label": "Formule", placeholder: "MONTANT" }),
        choix(m, "codeDevise", DEVISES.map((x) => [x, x]), { "aria-label": "Devise" }),
        d.mouvements.length > 2 ? bouton("×", () => { d.mouvements.splice(mi, 1); redessiner(); }, "tiny red") : "")), "", "editor-table-wrap"),
      p);
  });
  blocs.forEach((b) => b.querySelector("table")?.classList.add("editor-table"));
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
  const annuler = () => { brouillon = null; vMode = "liste"; afficherVersions(); };
  return el("div", {},
    el("div", { class: "between", style: "flex-wrap:wrap" },
      el("div", { class: "page-title" }, `${e.libelle} · ${cheminRub(e.idRubrique)} · Version ${brouillon.numero}`),
      bouton("← Versions", annuler, "tiny")),
    el("div", { class: "hint", style: "margin-top:10px" }, (() => {
      const act = versionActive(vEvt, aujourdhui());
      return act ? `Vous préparez la version ${brouillon.numero}, la nouvelle règle de ${e.code}. La version ${act.numeroVersion} reste appliquée jusqu’à l’activation de celle-ci ; à l’activation, elle pourra prendre le relais à sa date de début.`
        : `Vous préparez la version ${brouillon.numero} de ${e.code} : quels comptes débiter et créditer, et à partir de quand.`;
    })()),
    el("div", { class: "fields editor-bar" },
      el("div", { class: "field" }, el("label", {}, "Début de validité", debut)),
      el("div", { class: "field" }, el("label", {}, "Fin de validité (facultative)", fin))),
    el("div", { class: "field" }, el("label", {}, "Commentaire", comm)),
    el("div", { class: "between", style: "margin:14px 0 0" }, el("h2", {}, "Écritures de la version"),
      bouton("＋ Écriture", () => { brouillon.definitions.push({ libelle: `Écriture ${brouillon.definitions.length + 1}`, mouvements: [ligneVide("D"), ligneVide("C")] }); redessiner(); }, "tiny")),
    el("div", { class: "between" }, el("span", { class: "small muted" }, "Valeur / source : un montant du catalogue commun à tous les évènements."),
      bouton("＋ Nouvelle source", () => ajouterSource(), "tiny")),
    el("div", { class: "editor-help" }, "Chaque écriture doit être équilibrée séparément. Le circuit de validation est commun à la version. Une ligne reprend le montant de sa source multiplié par sa formule : MONTANT (100 %) ou MONTANT * 0.5 (50 %)."),
    blocs,
    el("div", { class: "editor-footer" }, bouton("Annuler", annuler), bouton("Enregistrer le brouillon", enregistrer, "primary")));
}

// =================== GÉNÉRER UNE ÉCRITURE (tiroir) ===================
async function ouvrirTiroir(code) {
  $("#tiroir").hidden = false;
  $("#g-resultat").replaceChildren();
  await preparerGeneration();
  if (typeof code === "string" && [...$("#g-evenement").options].some((o) => o.value === code)) { $("#g-evenement").value = code; champsMontants(); }
  $("#g-evenement").focus();
}
const fermerTiroir = () => { $("#tiroir").hidden = true; };
$$("[data-generer]").forEach((b) => b.onclick = () => ouvrirTiroir());
$("#fermer-tiroir").onclick = fermerTiroir;
$("#annuler-tiroir").onclick = fermerTiroir;
$("#tiroir").onclick = (ev) => { if (ev.target.id === "tiroir") fermerTiroir(); };
document.addEventListener("keydown", (ev) => { if (ev.key === "Escape") { fermerTiroir(); fermerFormulaire(); } });

async function preparerGeneration() {
  if (!param) await chargerParametrage();
  const sel = $("#g-evenement");
  const choisi = sel.value;
  const actifs = param.evenements.filter((e) => e.statut === "ACTIF" && param.versions.some((v) => v.idEvenement === e.id && v.statut === "ACTIF"));
  sel.replaceChildren(...actifs.map((e) => new Option(`${e.code} — ${e.libelle}`, e.code)));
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
    : "Aucune version active pour cet évènement à cette date : le moteur refusera.";
  if (!e) { zone.replaceChildren(el("p", { class: "empty" }, "Aucun évènement n’a de version active. Activez-en une dans « Évènements & schémas ».")); apercu(); return; }
  const ids = v ? [...new Set(v.definitions.flatMap((d) => d.mouvements.map((m) => m.idSourceValeur)))] : [];
  const anciens = Object.fromEntries($$("#g-montants input").map((i) => [i.name, i.value]));
  zone.replaceChildren(...ids.map((id) => { const s = srcDe(id); return el("label", {}, el("span", {}, s.libelle, el("small", {}, s.code)),
    el("input", { type: "number", step: "0.01", min: "0", inputmode: "decimal", name: s.code, required: true, value: anciens[s.code] ?? "", oninput: apercu })); }));
  apercu();
}
["#g-evenement", "#g-date"].forEach((s) => $(s).addEventListener("input", champsMontants));

function piece({ titre, info, lignes, totalD, totalC, balance }) {
  return el("article", { class: "piece" },
    el("div", { class: "piece-tete" }, el("div", {}, el("div", { class: "piece-numero" }, titre), el("div", { class: "piece-info" }, info))),
    el("table", {},
      el("thead", {}, el("tr", {}, el("th", {}, "Compte"), el("th", { class: "num" }, "Débit"), el("th", { class: "num" }, "Crédit"))),
      el("tbody", {}, lignes.map((l) => el("tr", {},
        el("td", {}, l.compte ? el("b", {}, l.compte) : el("span", { class: "manque" }, "compte manquant"), el("span", { class: "compte" }, l.devise)),
        tdNum(montant(l.debit) || "—"), tdNum(montant(l.credit) || "—")))),
      el("tfoot", {}, el("tr", {}, el("td", {}, "Total"), tdNum(montant(totalD)), tdNum(montant(totalC))))),
    el("div", { class: "balance " + balance[0] }, el("span", {}, balance[1]), el("span", {}, balance[2])));
}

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
    return piece({ titre: `Aperçu · ${d.libelle}`, info: `Version ${v.numeroVersion}`, lignes, totalD: tD, totalC: tC,
      balance: !rempli ? ["neutre", "Saisissez les montants pour voir l’écriture se former.", ""]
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
    message(`${r.length} écriture(s) équilibrée(s) générée(s) au statut Brouillon : ${r.map((x) => x.reference).join(", ")}. À valider par le comptable.`);
    fermerTiroir();
    nouvelles = new Set(r.map((x) => x.id));
    ecritureChoisie = r.length === 1 ? r[0].id : null;
    allerA("ecritures");
  } catch (e) {
    apercu();
    $("#g-resultat").prepend(el("div", { class: "refus" }, el("b", {}, "Le moteur a refusé la génération"), e.message));
  }
};

// =================== ÉCRITURES ET MOUVEMENTS ===================
let ecritures = [];
let ecritureChoisie = null;
let filtreStatut = "";
let ongletDetail = "mouvements";
let nouvelles = new Set();     // écritures tout juste générées, mises en évidence dans le journal

async function chargerEcritures() {
  try { ecritures = await api("/api/ecritures"); } catch (e) { message(e.message, false); return; }
  afficherEcritures();
  afficherMouvements();
  afficherAccueil();
  const e = ecritures.find((x) => x.id === ecritureChoisie);
  if (e && !$("#ecritures").hidden) ouvrirDetail(e);
}

$$("#e-onglets .tab").forEach((t) => t.onclick = () => {
  filtreStatut = t.dataset.filtre;
  $$("#e-onglets .tab").forEach((x) => x.classList.toggle("active", x === t));
  afficherEcritures();
});
$("#e-recherche").oninput = afficherEcritures;

function afficherEcritures() {
  const q = $("#e-recherche").value.trim().toLowerCase();
  const liste = ecritures.filter((e) => (!filtreStatut || e.statut === filtreStatut)
    && (!q || [e.reference, e.codeEvenement, e.libelleEvenement, e.libelle].some((x) => String(x ?? "").toLowerCase().includes(q))));
  remplirCorps("t-ecritures", liste.map((e) => ligneClasse(nouvelles.has(e.id) ? "nouveau" : "", el("b", {}, e.reference), e.libelleEvenement ?? e.codeEvenement, `V${e.numeroVersion}`,
    dateFr(e.dateComptable), tdNum(montant(e.montantSource)), e.codeDevise, statut(e.statut),
    bouton("Consulter →", () => { ecritureChoisie = e.id; ouvrirDetail(e); }, "link"))), 8,
    ecritures.length ? "Aucune écriture pour ce filtre." : "Aucune écriture. Générez-en une avec « ＋ Générer une écriture ».");
}

function fermerDetail() {
  ecritureChoisie = null;
  $("#detail-ecriture").hidden = true;
  $("#e-liste").hidden = false;
}

function ouvrirDetail(e) {
  $("#e-liste").hidden = true;
  const zone = $("#detail-ecriture");
  zone.hidden = false;
  const agir = (quoi, texte) => async () => {
    try {
      await post(`/api/ecritures/${e.id}/${quoi}`, { utilisateur: utilisateur() });
      message(texte);
      await chargerEcritures();
    } catch (err) { message(err.message, false); }
  };
  const onglets = el("div", { class: "tabs" }, [["mouvements", "Mouvements"], ["historique", "Historique"]].map(([k, t]) =>
    el("button", { type: "button", class: "tab" + (ongletDetail === k ? " active" : ""), onclick: () => { ongletDetail = k; ouvrirDetail(e); } }, t)));
  const historique = el("div", { class: "pad" },
    el("div", { class: "hint" }, `Création de la pièce par ${e.creePar ?? "—"} — ${dateHeure(e.dateCreation)}`),
    e.statut === "VALIDEE" ? el("div", { class: "hint", style: "margin-top:10px" }, `Écriture validée par ${e.validePar} — ${dateHeure(e.dateValidation)}, après contrôle de l’équilibre.`) : "",
    e.statut === "ANNULEE" ? el("div", { class: "hint", style: "margin-top:10px" }, "Écriture annulée : elle reste visible pour la traçabilité.") : "");
  const actions = e.statut === "BROUILLON"
    ? el("div", { class: "row-actions", style: "margin-top:14px" },
      bouton("✓ Valider l’écriture", agir("valider", `Écriture ${e.reference} validée.`), "primary"),
      bouton("Annuler l’écriture", () => { if (confirm("Annuler cette écriture ? Elle restera visible avec le statut « Annulée ».")) agir("annuler", "Écriture annulée.")(); }, "red"))
    : el("div", { class: "hint", style: "margin-top:14px" }, "La pièce validée ou annulée et les règles utilisées sont conservées.");
  if (e.statut === "BROUILLON" && !e.equilibree) actions.firstChild.disabled = true;
  const mouvements = [
    table(["N°", "Compte", "#Débit", "#Crédit", "Devise"], e.mouvements.map((m) => ligne(String(m.numeroLigne), el("b", {}, m.compteGeneral),
      tdNum(m.sens === "D" ? montant(m.montantDebit) : "—"), tdNum(m.sens === "C" ? montant(m.montantCredit) : "—"), m.codeDevise)), "Aucun mouvement"),
    el("div", { class: "pad" },
      el("div", { class: "totals" },
        el("div", { class: "total" }, el("span", { class: "muted small" }, "Total débit"), el("b", {}, montant(e.totalDebit))),
        el("div", { class: "total" }, el("span", { class: "muted small" }, "Total crédit"), el("b", {}, montant(e.totalCredit))),
        el("div", { class: "total" }, el("span", { class: "muted small" }, "Contrôle"), el("div", { style: "margin-top:8px" },
          el("span", { class: "pill " + (e.equilibree ? "green" : "red") }, e.equilibree ? "Équilibrée" : "Déséquilibrée")))),
      actions)];
  zone.replaceChildren(
    el("div", { class: "toolbar" }, bouton("← Retour au journal", () => { fermerDetail(); afficherEcritures(); }), statut(e.statut)),
    el("div", { class: "panel" },
      el("div", { class: "panel-head" }, el("span", {}, `${e.reference} — ${e.libelle}`)),
      el("div", { class: "pad" },
        el("div", { class: "info-grid" }, [
          ["Journal", e.codeJournal ?? "—"], ["Évènement", e.libelleEvenement ?? e.codeEvenement], ["Version appliquée", `V${e.numeroVersion}`],
          ["Date comptable", dateFr(e.dateComptable)], ["Devise", e.codeDevise],
          ["Définition d’écriture", e.libelleDefinition ?? ""], ["Montant source", montant(e.montantSource)],
          ["Application source", e.applicationSource ?? "—"], ["Référence de l’opération", e.referenceOperationSource || "—"],
        ].map(([t, v]) => el("div", {}, el("div", { class: "muted small" }, t), el("b", {}, v)))),
        onglets),
      ongletDetail === "historique" ? historique : mouvements));
}

$("#m-recherche").oninput = afficherMouvements;
function afficherMouvements() {
  const q = $("#m-recherche").value.trim().toLowerCase();
  const lignes = ecritures.flatMap((e) => e.mouvements.map((m) => ({ e, m })))
    .filter(({ e, m }) => !q || m.compteGeneral.toLowerCase().includes(q) || e.reference.toLowerCase().includes(q));
  remplirCorps("t-mouvements", lignes.map(({ e, m }) => ligne(e.reference, statut(e.statut), el("b", {}, m.compteGeneral),
    tdNum(m.sens === "D" ? montant(m.montantDebit) : "—"), tdNum(m.sens === "C" ? montant(m.montantCredit) : "—"), m.codeDevise,
    bouton("Consulter", () => { ecritureChoisie = e.id; allerA("ecritures"); }, "link"))), 7,
    ecritures.length ? "Aucun mouvement pour cette recherche." : "Aucun mouvement. Générez des écritures d’abord.");
  // Totaux de la sélection, hors écritures annulées : utile pour vérifier un compte.
  const comptees = lignes.filter(({ e }) => e.statut !== "ANNULEE");
  const somme = (k) => comptees.reduce((s, { m }) => s + Number(m[k] || 0), 0);
  $("#m-totaux").replaceChildren(el("tr", {}, el("td", { colspan: 3 }, el("b", {}, `Total (${comptees.length} mouvement(s), hors annulées)`)),
    tdNum(el("b", {}, montant(somme("montantDebit")))), tdNum(el("b", {}, montant(somme("montantCredit")))), el("td", { colspan: 2 }, "")));
}

// =================== VUE D'ENSEMBLE ===================
function afficherAccueil() {
  if (!param) return;
  const chiffres = [["Rubriques", param.rubriques.length], ["Comptes", param.comptes.length], ["Journaux", param.journaux.length], ["Évènements", param.evenements.length],
    ["Versions actives", param.versions.filter((v) => v.statut === "ACTIF").length], ["Écritures validées", ecritures.filter((e) => e.statut === "VALIDEE").length]];
  $("#a-chiffres").replaceChildren(...chiffres.map(([t, n]) => el("div", { class: "metric" },
    el("div", { class: "muted small" }, t), el("strong", {}, String(n)), el("div", { class: "muted small" }, "Moteur comptable"))));
  const versionsAFaire = param.versions.filter((v) => ["BROUILLON", "TRANSMIS", "VERIFIE", "REJETE"].includes(v.statut));
  const QUI = { BROUILLON: "Gestionnaire · à transmettre", TRANSMIS: "Comptable · à vérifier", VERIFIE: "Comptable · à activer", REJETE: "Gestionnaire · à corriger" };
  const brouillons = ecritures.filter((e) => e.statut === "BROUILLON");
  const aFaire = [
    ...versionsAFaire.map((v) => { const e = evtDe(v.idEvenement); return ligne(`${e?.code} · version ${v.numeroVersion}`, statut(v.statut), QUI[v.statut],
      bouton("Ouvrir →", () => { vEvt = v.idEvenement; vVersion = v.id; vMode = "detail"; $("#v-type").value = ""; allerA("setup"); afficherVersions(); }, "link")); }),
    ...param.evenements.filter((e) => e.statut === "ACTIF" && !versionActive(e.id, aujourdhui()) && !versionsAFaire.some((v) => v.idEvenement === e.id))
      .map((e) => ligne(`${e.code} · ${e.libelle}`, el("span", { class: "pill amber" }, "Sans version active"),
        "Gestionnaire · créer la version (les comptes)",
        bouton("Ouvrir →", () => { vEvt = e.id; vMode = "liste"; $("#v-type").value = ""; allerA("setup"); afficherVersions(); }, "link"))),
    ...brouillons.map((e) => ligne(e.reference, statut(e.statut), "Comptable · à valider",
      bouton("Ouvrir →", () => { ecritureChoisie = e.id; allerA("ecritures"); }, "link"))),
  ];
  remplirCorps("a-afaire", aFaire, 4, "Rien en attente : tout le paramétrage est actif et toutes les écritures sont traitées.");
  remplirCorps("a-ecritures", ecritures.slice(0, 5).map((e) => ligne(el("b", {}, e.reference), e.libelleEvenement ?? e.codeEvenement,
    tdNum(`${montant(e.montantSource)} ${e.codeDevise}`), statut(e.statut))), 4, "Aucune écriture pour l’instant.");
}

// ---------- Exporter les données (comme la maquette) ----------
$("#exporter").onclick = async () => {
  try {
    const [p, e] = await Promise.all([api("/api/parametrage"), api("/api/ecritures")]);
    const json = JSON.stringify({ exporteLe: new Date().toISOString(), parametrage: p, ecritures: e }, null, 2);
    const lien = el("a", { href: URL.createObjectURL(new Blob([json], { type: "application/json" })), download: "moteur_comptable_donnees.json" });
    document.body.append(lien); lien.click(); lien.remove();
  } catch (err) { message(err.message, false); }
};

// =================== RETOURS ===================
const STATUTS_RETOUR = { NON_TESTE: "Non testé", VALIDE: "Valide", PAS_VALIDE: "Pas valide", RESTE_A_FAIRE: "Reste à faire" };
let retours = [];

async function chargerRetours() {
  try { retours = await api("/api/retours"); } catch (e) {
    const texte = /404/.test(e.message) && !e.code
      ? "La grille de retours n'est pas encore disponible sur le serveur : il est en cours de mise à jour. Réessayez dans quelques minutes."
      : e.message;
    $("#t-retours").replaceChildren(el("tr", {}, el("td", { colspan: 5, class: "empty" }, texte)));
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
  if (!liste.length) { corps.replaceChildren(el("tr", {}, el("td", { colspan: 5, class: "empty" }, "Aucun point pour ce filtre."))); return; }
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
      el("td", {}, r.ajouteParTesteur ? bouton("Supprimer", async () => {
        if (!confirm("Supprimer ce point ?")) return;
        try { await api(`/api/retours/${r.id}`, { method: "DELETE" }); await chargerRetours(); } catch (e) { message(e.message, false); }
      }, "link") : ""));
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
  const csv = "﻿" + lignes.map((l) => l.map(champ).join(";")).join("\r\n");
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

// ---------- Démarrage : on arrive sur « Évènements & schémas », comme la maquette ----------
allerA("setup");
attendreServeur()
  .then(chargerParametrage)
  .then(chargerEcritures)
  .catch((e) => message(e.message, false));
