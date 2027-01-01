# Suivi

## Étapes
- [x] 1. Les tâches : projet avec le kit, connexion à Nextcloud, affichage des
  tâches — codée le 29/12/2026, **validée sur le téléphone le 30/12/2026**
  (« Ça marche », avec l'APK d'essai de la branche
  `claude/gallant-ptolemy-uz1tfd`). Clé de signature en place le 30/12/2026.
- [x] 2. Les mails et les PDF : boîte mail, liens, contacts trouvés, import et
  partage de PDF, rangement dans `Assistant-IA/` — codée le 30/12/2026, fusionnée
  le 30/12/2026 ([auborddulit/magnum-pa#3](https://github.com/auborddulit/magnum-pa/pull/3)),
  **validée sur le téléphone le 01/01/2027**.
- [x] 3. L'assistant : IA en mode test, questions et réponses, note de la tâche
  — codée le 30/12/2026, fusionnée le 30/12/2026
  ([auborddulit/magnum-pa#4](https://github.com/auborddulit/magnum-pa/pull/4)),
  **validée sur le téléphone le 01/01/2027**.
- [x] 4. L'autonomie : dépôt des brouillons, passage du lundi, notification,
  recherche sur le Web — codée et fusionnée le 30/12/2026
  ([auborddulit/magnum-pa#5](https://github.com/auborddulit/magnum-pa/pull/5)),
  **validée sur le téléphone le 01/01/2027** (« Oui, tout marche »).

## Décisions prises
- Nom : Magnum P.A. (P.A. pour *personal assistant*). Icône : une bulle de
  dialogue moustachue. La moustache est une caricature de moustache de flic :
  un chevron épais, aux pointes tombantes.
- App Android, dans un dépôt à part. Elle reprend le socle de John McClean,
  dont la version Android sera abandonnée au profit du Raspberry Pi.
- Point de départ : une liste dédiée dans Nextcloud Tâches. L'app ne lit
  qu'elle.
- Liens d'une tâche : contacts, noms de domaine et mots-clés, rattachés dans
  l'app. Un seul lien suffit, y compris des mots-clés seuls : l'app liste alors
  les contacts trouvés dans les mails, à rattacher d'un geste.
- Questions et réponses dans l'app, synchronisées dans la note de la tâche.
- PDF : pièces jointes des mails, import depuis l'app, partage Android
  (FairScan). Dossier Nextcloud : `Assistant-IA/`.
- Recherche de contacts sur le Web : oui, à la demande, tâche par tâche, pour
  des professionnels seulement. Appel séparé, qui ne voit ni mail ni PDF.
  Résultats « à vérifier », avec leur source.
- L'app n'envoie rien, ne supprime rien et démarre en mode test.
- Un passage par semaine, le lundi vers 12 h, plus le bouton « Faire le point ».
- Brouillons : jamais déposés d'office. L'utilisateur les lit dans l'app, puis
  touche « Déposer dans Brouillons ».
- Maquette de l'accueil : base validée, puis retravaillée pour des choix
  rapides (`maquettes/01-accueil.png`), avec l'écran d'une tâche
  (`02-tache.png`) et le partage d'un PDF (`03-partage.png`). Les trois sont
  validées.
- Après une réponse, l'app refait le point de la tâche tout de suite.
- Quatre étapes de codage au lieu de neuf, à la demande de l'utilisateur.
- Une décision, un geste : les questions arrivent avec des réponses à toucher,
  les brouillons avec « Lire » et « Déposer », depuis l'accueil.
- Vocabulaire : passage, point, « Faire le point », « À toi », « Déposer ».

## Étape 1 : ce qui a été décidé

Par l'utilisateur, sur les maquettes `maquettes/04-etape-1-*.png` :
- Accueil sans le sélecteur « À toi · Toutes » tant qu'il n'y a ni question ni
  brouillon (il arrivera à l'étape 3).
- Le choix de la liste propose aussi les listes de tâches vides.

- Connexion à Nextcloud **par le navigateur**, sur le principe de Harry Popote,
  demandée pendant l'étape (maquettes `maquettes/05-connexion-*.png`, validées
  le 30/12/2026). Le cahier des charges prévoyait trois champs (adresse,
  identifiant, mot de passe d'application) : la saisie à la main reste, en
  secours, sur un écran à part. Les écrans 3 et 4 de `04-etape-1-a-*.png` sont
  remplacés par ceux de `05-connexion-*.png`.
- « Oublier ce compte » efface tout du téléphone et ne retire rien dans
  Nextcloud : l'écran dit où le faire soi-même.

- Clé de signature : neuve, propre à cette app, créée par l'utilisateur sur
  son téléphone le 30/12/2026, comme pour John McClean. Deux secrets
  suffisent : `KEYSTORE_BASE64` et `KEYSTORE_PASSWORD` (pas d'alias : la
  fabrication prend la clé du fichier). L'utilisateur en garde une copie ;
  sans elle, plus aucune mise à jour ne pourrait remplacer l'app installée.

Par Claude Code (choix techniques, à reprendre aux étapes suivantes) :
- Outils : les mêmes versions que John McClean (Gradle 9.9.4, Android Gradle
  Plugin 9.5.3, Kotlin 2.5.0, compileSdk 37.2, targetSdk 36, minSdk 29, JDK 21).
- Nextcloud lu avec OkHttp 5.5.1 (Apache 2.0, compatible GPL), demandes CalDAV
  écrites à la main (`nextcloud/Dav.kt`, `Nextcloud.kt`). Fiches de tâches et
  réponses XML lues à la main (`ICalendrier.kt`, `Xml.kt`) : aucune
  bibliothèque iCalendar. Le code de Task Norris n'est pas repris (AGPL).
- Découverte des listes : `remote.php/dav/`, sinon `.well-known/caldav`, puis
  le compte, ses agendas, et seulement ceux qui acceptent des tâches.
- Liaison : https seulement, certificat vérifié par Android, aucune redirection
  suivie d'office. Le mot de passe ne part que vers le serveur du compte, en
  https ; un renvoi ailleurs arrête tout (`Panne.RENVOIE_AILLEURS`).
- Un serveur a souvent deux adresses. Quand la liaison rate sur les deux, l'app
  garde la raison la plus parlante : un certificat refusé passe avant une
  adresse restée muette (`Dav.panne`). Trouvé par la fabrication GitHub, où le
  faux serveur des essais a deux adresses.
- Connexion par le navigateur (`nextcloud/ConnexionNavigateur.kt`, le « Login
  Flow v2 » de Nextcloud) : l'app demande une page de connexion, l'ouvre dans
  le navigateur du téléphone (onglet du navigateur par-dessus l'app, avec
  `androidx.browser`, Apache 2.0, sans service Google), puis demande toutes les
  3 secondes si l'accord est donné, et tout de suite au retour dans l'app.
  Nextcloud remet alors un mot de passe d'application créé pour l'app, sous le
  nom « Magnum P.A. ». Le compte est essayé, puis enregistré comme avant.
- Sécurité de cette connexion : https seulement ; la page et le guichet
  annoncés par le serveur doivent être chez lui (même nom, même port), sinon
  tout s'arrête et rien n'y part ; l'adresse du compte reste celle écrite par
  l'utilisateur, quoi que réponde le serveur. Un serveur mal réglé qui annonce
  « http:// » est joint en https, chez lui.
- La demande en cours (`connexion-en-cours`, 20 minutes au plus) est gardée
  chiffrée dans le coffre : si Android ferme l'app pendant que l'utilisateur
  est dans le navigateur, l'attente reprend à la réouverture. Elle est effacée
  dès que la connexion aboutit, rate ou est abandonnée.
- Après l'accord, l'app essaie de revenir devant le navigateur toute seule.
  Android peut le refuser : l'utilisateur ferme alors le navigateur et trouve
  l'app connectée.
- Le code est écrit pour cette app ; rien n'est recopié de Harry Popote (MIT)
  ni de Task Norris (AGPL).
- Écran du compte connecté : plus de champ à retaper. Si l'accès est retiré
  côté Nextcloud, « Tester la connexion » le dit ; il faut alors oublier le
  compte et se reconnecter (la liste est à rechoisir).
- Repère de version de la liste : `getctag`, sinon `sync-token`. Si le repère
  n'a pas changé, les tâches ne sont pas relues.
- Tâches gardées : Room, base « magnum », version 1, table `tache(cle, contenu)`.
  Le contenu est chiffré (AES-256-GCM) avec une clé à part, elle-même rangée
  dans le coffre (`CoffreFort`, clé Android Keystore « magnum-pa »). La clé de
  ligne est une empreinte de l'adresse de la tâche : elle ne dit rien d'elle.
  À chaque nouvelle version de la base : écrire la migration et son essai.
- Coffre : `compte`, `liste`, `repere`, `cle-des-contenus`. Sauvegardes
  Android coupées (`allowBackup="false"`).
- Règle 3 : une fois la liste choisie, un passage ne demande que cette liste.
  Le nombre de tâches des autres listes n'est demandé (sans leur contenu) que
  sur l'écran « Liste de tâches », quand l'utilisateur l'ouvre pour choisir.
- Tâches affichées : non terminées (ni `COMPLETED`, ni `STATUS:COMPLETED` ou
  `CANCELLED`), triées par échéance la plus proche, puis sans échéance, par titre.
- « Faire le point » ne fait que relire la liste à cette étape, et le dit dans
  le bandeau. (Jusqu'au 01/01/2027, l'app relisait aussi la liste à chaque ouverture.)
- La ligne « Mode test » est déjà sur l'accueil : à cette étape, l'app ne sait
  de toute façon rien écrire.
- « Ajouter mon Nextcloud » plutôt que « Relier » : ce mot est réservé aux liens
  d'une tâche.
- Langue : Android la garde depuis Android 13 ; avant, l'app la garde dans ses
  préférences (`Langue.kt`).
- Icône de lanceur : bulle blanche, moustache sarcelle, fond gris foncé, comme
  les autres apps.
- Essais : 134 tests sur l'ordinateur, face à un faux Nextcloud en https
  (`FauxNextcloud`), avec des données inventées. `ParcoursTest` rejoue les
  gestes de l'étape, du premier lancement à l'ouverture d'une tâche.

## Étape 1 : ce qui n'a pas pu être vérifié ici
- Rien n'a été essayé sur un vrai téléphone ni face à un vrai Nextcloud.
- Le coffre d'Android (Keystore) n'existe pas sur l'ordinateur des essais : le
  chiffrement y est testé avec une clé d'essai.
- (Levé le 30/12/2026 par l'essai de l'utilisateur sur son téléphone, face à
  son Nextcloud : l'ensemble de l'étape « marche ». Les points ci-dessous
  restent non vérifiés par des tests automatiques.)
- La connexion par le navigateur avec un vrai navigateur : l'ouverture de
  l'onglet, le retour automatique dans l'app et la reprise après fermeture ne
  se vérifient que sur le téléphone. Les essais jouent le navigateur à la main.
- Le changement de langue sous Android 13 et plus : l'essai vérifie seulement
  que la langue est bien confiée à Android.
- La fabrication par GitHub Actions : elle ne tournera qu'à l'ouverture de la
  demande de fusion. Les mêmes commandes passent ici.

## Étape 2 : ce qui a été décidé

Par l'utilisateur, sur les maquettes `maquettes/06-etape-2-*.png` (douze
écrans, validées le 30/12/2026) :
- Accueil : une seule liste, avec les tâches sans lien en haut, à part
  (« À relier »), puis les autres (« Suivies »).
- Un mail lié s'ouvre dans l'app, en texte ; un PDF s'ouvre dans le lecteur
  du téléphone.
- Une photo est rangée telle quelle, sans être transformée en PDF.
- Relier une tâche : un panneau « Qui s'en occupe ? », où la boîte propose des
  personnes, leur entreprise et le mot écrit, avec le nombre de mails de
  chacun. Sur l'accueil, les mots du titre que la boîte connaît se touchent
  directement.
- Boîte mail : un formulaire à **trois champs** (adresse, mot de passe,
  serveur), contre l'avis de Claude Code qui en proposait deux. Le reste
  (identifiant, sécurité, port) est dans « Réglages avancés ».
- Bouton « Ajouter » : une photo prise tout de suite, ou un fichier.
- Les mails liés s'affichent par conversation.
- Avec un contact et un mot-clé, les autres expéditeurs sortent des mails liés
  mais restent proposés à rattacher.
- Après un partage, l'app montre la tâche, avec le bandeau « Rangé dans … ».
- Une tâche renommée garde son dossier d'origine dans `Assistant-IA/`.

Écarts avec le cahier des charges, voulus par ces maquettes :
- Le bouton flottant de la tâche dit « Ajouter » (photo ou fichier), pas
  « Ajouter un PDF ».
- « Contacts trouvés » s'appelle « Ils t'ont écrit là-dessus ».
- « Écarter » porte sur une conversation entière, pas sur un mail. Ses
  réponses futures ne reviennent pas non plus.
- « Période de recherche » est rangée sous « Boîte mail » dans les réglages
  (30 jours, 90 jours, 6 mois ou 1 an), en attendant la section « Passages »
  de l'étape 4.
- Sur l'accueil, le compte d'une tâche dit « 6 mails · 3 fichiers » : les
  photos comptent aussi, « 3 PDF » aurait été faux.
- Les liens restent sur le téléphone à cette étape. Leur copie dans la note de
  la tâche arrive avec le bloc de l'étape 3.
- La revue des mails avant le premier envoi à l'IA (mots-clés seuls) arrive
  aussi à l'étape 3 : d'ici là, « Écarter » fait le tri.

Par Claude Code (choix techniques, à reprendre aux étapes suivantes) :
- Boîte mail lue avec le module IMAP d'Eclipse Angus (`org.eclipse.angus:imap`,
  EPL 2.0 avec GPL en licence secondaire : compatible). Le module qui sait
  envoyer n'est pas embarqué, et `verifierSansEnvoi` le vérifie toujours
  (règle 1). Code repris de John McClean et adapté (`mail/`).
- Lecture seule : dossiers ouverts en lecture (`EXAMINE`), `BODY.PEEK`, aucune
  commande qui marque, déplace, copie, supprime ou dépose. Les essais relèvent
  les commandes envoyées et le vérifient (règle 2).
- Le nom du serveur est vérifié dans son certificat avant l'envoi du mot de
  passe ; STARTTLS est exigé quand il est choisi ; TLS 1.2 ou 1.3.
- Recherche faite par le serveur, jamais en téléchargeant la boîte : par
  en-tête pour les personnes (puis revérifiée ici sur l'adresse exacte ou le
  domaine), par objet et texte pour les mots. Limite connue : un nom écrit avec
  des accents dans un en-tête peut échapper à la recherche par nom.
- Liens : `liens/Liens.kt`. Un domaine partagé (gmail.com, orange.fr…) n'est
  jamais accepté. Conversations regroupées par Message-ID, In-Reply-To et
  References. Mots proposés : les trois plus longs mots du titre, hors mots
  banals, et seulement ceux que la boîte connaît.
- Ce que le téléphone garde par tâche (`taches/Suivi.kt`) : liens,
  conversations écartées, dossier, mails liés, ceux qui ont écrit, fichiers.
  Base Room en **version 2** : tables `suivi` et `mail`, contenus chiffrés
  comme les tâches ; migration 1 → 2 écrite et essayée (`SuivisTest`).
- Le passage (`taches/Enquete.kt`) : après la liste de tâches, les fichiers de
  chaque dossier, puis une seule connexion à la boîte pour toutes les tâches.
  20 mails au plus par tâche, texte gardé jusqu'à 20 000 caractères. Un mail
  déjà lu n'est pas relu. En cas de panne, chaque tâche garde son dernier état
  (règle 10).
- Quand la boîte est relue : « Faire le point » relit tout ; l'ouverture de
  l'app ne relit rien (depuis le 01/01/2027) ; une tâche
  dont un lien vient de changer est relue tout de suite, seule.
- Fichiers (`nextcloud/Fichiers.kt`) : WebDAV sous
  `remote.php/dav/files/<compte>/Assistant-IA/` et nulle part ailleurs, même
  avec un nom piégé (essayé). Jamais d'écrasement : `If-None-Match: *`, puis
  « nom 2 », « nom 3 »… Seuls PROPFIND, MKCOL, PUT et GET sont utilisés. Le
  dossier n'est créé qu'au premier rangement, pas à la lecture.
- Dossier d'une tâche : son titre nettoyé, fixé au premier passage ; deux
  tâches du même titre ont deux dossiers (« … 2 »).
- Fichiers acceptés : PDF et images, 30 Mo au plus, en entier ou pas du tout.
  Au-delà, rien n'est rangé et le bandeau le dit.
- Photo : prise par l'appareil photo du téléphone, auquel l'app prête un
  fichier vide. **Aucune permission ajoutée** : l'app ne demande toujours
  qu'Internet (essayé).
- Ouvrir un PDF : le fichier est posé dans le cache de l'app et prêté en
  lecture seule au lecteur du téléphone (`FileProvider`, deux dossiers du
  cache seulement). Rien n'en reste.
- Partage : l'app n'accepte que `application/pdf` et `image/*`, et seulement
  une adresse « content: » prêtée par Android, jamais un chemin de fichier.
  L'activité passe en `singleTask` : un partage rouvre l'app déjà lancée.
- Oublier la boîte efface son mot de passe et les mails gardés ; oublier le
  compte Nextcloud efface les tâches et les fichiers vus. **Dans les deux cas
  les liens restent** : à confirmer par l'utilisateur.
- Coffre : `boite`, `envoyes`, `passage` s'ajoutent. Préférences : `periode`.
- Essais : 238 tests sur l'ordinateur, face à une fausse boîte mail en TLS
  (GreenMail, Apache 2.0, pour les essais seulement) et au faux Nextcloud.
  `ParcoursEtape2Test` rejoue les gestes de l'étape.

## Étape 2 : ce qui n'a pas pu être vérifié ici
- Rien n'a été essayé sur un vrai téléphone, ni face à une vraie boîte mail :
  la recherche dépend du serveur (GreenMail n'est pas Dovecot ni Gmail).
- Les écrans n'ont pas été regardés à l'œil : les essais vérifient ce qui est
  écrit et ce qui se touche, pas l'allure. À comparer aux maquettes.
- L'appareil photo, le sélecteur de fichiers, le lecteur de PDF et le partage
  depuis FairScan : les essais jouent ces apps à la main.
- Les panneaux du bas avec le clavier ouvert, et le texte agrandi au maximum.
- La durée d'un passage sur une grosse boîte.

## Étape 3 : ce qui a été décidé

Par l'utilisateur, le 30/12/2026, avant le code :
- Règle de conception, à tenir pour toute la suite : **un parcours qu'on ne
  fait qu'une fois (la clé) peut être long et explicite ; un geste qui revient
  tous les jours doit être court, avec des réponses à toucher.**
- Les photos rangées dans une tâche partent vers Claude, comme les PDF.
- Au plus 60 pages de PDF par tâche et par point (réglable). Un PDF laissé de
  côté est nommé, avec la raison.
- En attendant le dépôt de l'étape 4 : « Lire » et « Copier » sur un brouillon.
- « Faire le point » annonce le nombre de tâches qui partent et attend un
  accord la première fois seulement.
- Retoucher un brouillon : « Plus court », « Plus ferme », « Plus aimable » et
  « Autre… » sous le brouillon. Chaque retouche est un appel, compté dans la
  limite du jour.
- Maquettes `maquettes/07-etape-3-*.png` validées : seize écrans, puis la
  planche E (retouches d'un brouillon, écrans 17 à 19).

Conséquences de la règle, annoncées à l'utilisateur :
- l'assistant doit presque toujours proposer des réponses à toucher, même pour
  une date ; le champ libre reste derrière « Autre… » ;
- ce qui manque dans un brouillon (`[À COMPLÉTER]`) arrive comme une question
  dans « À toi ».

Relevé dans la documentation de l'API (30/12/2026), à revérifier avant de coder
l'appel : en-tête `anthropic-version: 2026-10-21` ; sortie JSON imposée par
`output_config.format` (pas de longueur ni de nombre imposés dans le schéma :
tout est revérifié dans l'app) ; arrêt `schema_enforcement_failed` ou `refusal`
à traiter comme une réponse invalide ; PDF en base64 sans option particulière,
600 pages et 128 Mo par demande, pas de PDF protégé par mot de passe, chaque
page compte environ 3 000 à 4 500 unités ; images JPEG, PNG, GIF ou WebP,
10 Mo et 8 000 points de côté au plus ; la clé se teste sans rien dépenser en
demandant la liste des modèles.

Par Claude Code, pendant le code (bibliothèques, organisation, détails) :
- **Quand Claude est appelé.** Seulement par « Faire le point », par une
  réponse qui règle la dernière question d'une tâche, par « Oui, lis-les » et
  par une retouche. Jamais à l'ouverture de l'app. Pas non plus quand la boîte
  ou les fichiers n'ont pas pu être lus pendant ce passage : le point serait
  fait sur des données incomplètes.
- **Rappeler ou non.** Une empreinte de ce qui partirait (titre, note, mails,
  fichiers, réponses, consignes, modèle) est gardée avec le point. Même
  empreinte : aucun appel.
- **Le temps d'annuler.** Après une réponse, l'app attend environ onze
  secondes, le temps du bandeau « Annuler », avant de rappeler Claude ou
  d'écrire dans la note.
- **Données et consignes.** Les consignes sont dans le message système ; la
  tâche, les mails et les fichiers sont à part, entre des balises au nom tiré
  au hasard à chaque appel, et les chevrons du texte lu sont remplacés. Aucun
  outil, aucun historique. La réponse est un JSON imposé par l'API, puis
  revérifié champ par champ ; au moindre écart, elle est jetée.
- **Mails.** Du plus ancien au plus récent, 8 000 caractères au plus chacun,
  avec « (coupé) » quand c'est le cas.
- **Fichiers.** D'abord ceux du dossier de la tâche, puis les pièces jointes,
  les plus récentes d'abord, jusqu'à la limite de pages (une photo = une page),
  15 Mo par fichier et 20 Mo en tout. Chaque fichier laissé de côté est nommé
  avec sa raison, dans l'app et à Claude. Les pages sont comptées par Android,
  sans bibliothèque. Les grandes photos sont réduites pour l'envoi ; l'original
  n'est pas touché. Les pièces jointes sont reprises dans la boîte à chaque
  point, sans copie durable.
- **Destinataire d'un brouillon (règle 6).** Accepté seulement si c'est un
  contact rattaché à la tâche, ou l'expéditeur d'un mail reçu de la
  conversation à laquelle il répond. Sinon le brouillon est refusé et devient
  une question, « À qui dois-je écrire ? ».
- **Pannes.** Clé refusée, crédit, plafond, modèle, Claude débordé, réseau,
  limite du jour : le passage s'arrête et l'accueil dit quoi faire. Réponse
  invalide, refus ou tâche trop lourde : seule cette tâche est marquée « Point
  à refaire », le passage continue. Dans tous les cas, rien n'est écrit et la
  tâche garde son dernier point.
- **Limite du jour.** Comptée sur le téléphone, avant chaque appel, retouches
  comprises. Choix : 10, 30 ou 60. Pages par tâche : 20, 60 ou 120.
- **Retouche.** Un appel à part, qui ne reçoit que le brouillon et la demande :
  ni mail, ni note, ni fichier. Le destinataire ne change pas.
- **Note de la tâche.** Lecture de la fiche avec son repère de version, puis
  écriture seulement si le serveur a toujours cette version ; sinon relecture
  et nouvel essai, trois fois au plus. Seule la ligne de la note change dans la
  fiche ; tout le reste est gardé tel quel. Rien n'est écrit si le serveur ne
  donne pas de repère de version, si la tâche est terminée, si elle n'est pas
  dans la liste suivie, ou si mon bloc est abîmé.
- **Hors du mode test**, le bloc est remis à jour après un point, une réponse,
  un changement de lien et à chaque passage. Une réponse écrite à la main sous
  une question (`> réponse`) est relue au passage suivant.
- **Liens.** Repris depuis le bloc de la note seulement pour une tâche qui n'a
  aucun lien sur ce téléphone et que l'utilisateur n'a jamais touchée.
- **Mots seuls.** Changer les liens d'une tâche redemande « Oui, lis-les »
  avant le prochain envoi.
- **Consignes.** Gardées dans le coffre chiffré, jamais dans le dépôt. « Remettre
  le texte d'origine » remplit le champ sans rien enregistrer.
- **Clé.** Testée par la liste des modèles, qui ne coûte rien et n'envoie
  aucune donnée. Le presse-papiers n'est lu qu'au geste « Coller ».
- **Sans nouvelle bibliothèque** : l'appel passe par celle qui parle déjà à
  Nextcloud. Pas de nouvelle table : le point d'une tâche est rangé avec son
  suivi, chiffré.
- **Écran d'une tâche.** Le point et « À toi » viennent en premier ; les liens,
  les fichiers et les mails gardent l'ordre de l'étape 2.

## Étape 3 : ce qui n'a pas pu être vérifié ici
- Rien n'a été essayé avec une vraie clé ni face au vrai service Claude : les
  essais jouent ses réponses. La qualité des points, des questions et des
  brouillons, leur coût réel et leur durée sont à voir sur le téléphone.
- Le compte des pages et la réduction des photos passent par Android : ici,
  les essais les remplacent.
- L'écriture du bloc dans la note n'a été essayée que face à un faux Nextcloud.
- Les écrans n'ont pas été regardés à l'œil, ni avec le texte agrandi, ni avec
  un lecteur d'écran.
- Le presse-papiers : « Coller » la clé et « Copier » un brouillon.

## Étape 4 : ce qui a été décidé

Par l'utilisateur, le 30/12/2026, avant le code :
- Le passage automatique n'appelle Claude qu'après le premier accord donné à
  la main (« Faire le point », puis « Continuer »). Avant, il relit seulement
  les tâches et les mails.
- Un passage qui ne trouve rien pour l'utilisateur n'envoie aucune
  notification. Une notification part quand une décision attend, ou quand
  l'assistant est bloqué.
- L'autorisation des notifications est demandée après le premier point réussi,
  avec une phrase d'explication, une seule fois.
- Un contact trouvé sur le Web sans adresse mail se rattache par son site (nom
  de domaine). Aucun brouillon ne lui est préparé tant que son adresse n'est
  pas connue.
- Maquettes `maquettes/08-etape-4-*.png` (seize écrans) validées.

Relevé dans la documentation de l'API (30/12/2026) pour la recherche sur le
Web : l'outil existe toujours, sans réglage à activer sauf si l'organisation
l'a coupé ; 10 dollars les 1 000 recherches, plus le texte des résultats ; un
nombre de recherches plafonné par appel ; le nombre fait est donné dans la
réponse ; la réponse JSON imposée reste possible, à lire dans le dernier bloc
de texte ; un appel peut s'arrêter en pause et doit alors être repris.

Décidé seul pendant le code (bibliothèques, organisation, détails) :
- **Dépôt des brouillons.** Le dossier est celui que la boîte désigne par son
  rôle ; sinon l'app le demande une fois, en montrant les dossiers avec leur
  nombre de messages, et ne le devine jamais d'après son nom. Le brouillon
  déposé porte le marqueur « brouillon », l'adresse de l'utilisateur, et pour
  une réponse les en-têtes de la conversation. Les réglages affichent « Dossier
  des brouillons » (maquette 7) ; « Dossier des envoyés » reste sur l'écran de
  la boîte. Après une retouche, « Déposer » en dépose un nouveau et le dit.
- **Passages.** WorkManager 2.12.0 (Apache 2.0), sans service permanent : la
  permission de service au premier plan amenée par la bibliothèque est retirée.
  Un passage sans écran fait la même chose que « Faire le point », rien de
  plus : jamais de brouillon déposé, jamais de recherche sur le Web, aucune
  note écrite en mode test. Un seul passage à la fois, y compris avec le
  bouton. Après un échec passager, Android réessaie en attendant de plus en
  plus longtemps (15 min, puis le double…), quatre fois au plus ; un blocage
  que seul l'utilisateur peut lever (mot de passe, clé, crédit) ne se retente
  pas. Heures proposées : 7, 9, 12, 14, 18, 20 h, et « Autre… ».
- **Notification.** Une seule, remplacée à chaque passage, visible écran
  verrouillé : « 2 questions · 1 brouillon ». Bloqué : « Je n'ai pas pu faire
  le point ». Nouvelles permissions de l'app : notifications, état du réseau,
  reprise après un redémarrage du téléphone.
- **Recherche sur le Web.** Outil de recherche de l'API dans sa version simple
  (`web_search_20250305`) : la version plus récente demande un second outil,
  ce que la règle 6 interdit. Aucune position envoyée. Les consignes de
  l'utilisateur n'entrent pas dans cet appel. Un résultat n'est gardé que si
  sa source est une page chiffrée d'un site que le moteur a réellement rendu :
  une source inventée est écartée. Huit contacts au plus. Une recherche qui
  n'a pas eu lieu (pas de réseau, clé refusée…) n'est pas comptée. Une
  recherche sans résultat ne remplace pas la précédente. Le « site » d'un
  contact ne se rattache pas s'il est chez un grand hébergeur (réseau social,
  annuaire) : il ramènerait les mails d'inconnus.
- **Ajout hors maquette, demandé par le cahier des charges (« réglables ») :**
  une fois la recherche allumée, les réglages montrent deux lignes,
  « Recherches par jour » (3, 5, 10) et « Questions au moteur, par recherche »
  (2, 3, 5).
- L'analyse d'une tâche reçoit, comme avant, les adresses des contacts
  rattachés ; elle ne reçoit rien d'autre de ce que le Web a rendu.

## Étape 4 : ce qui n'a pas pu être vérifié ici
- Rien n'a tourné sur un vrai téléphone : ni le passage lancé par Android
  (heure réelle, économie d'énergie, redémarrage), ni la notification, ni la
  demande d'autorisation d'Android.
- Le dépôt d'un brouillon n'a été essayé que sur un faux serveur de mail, qui
  n'annonce pas le rôle des dossiers : la reconnaissance du dossier Brouillons
  par son rôle est vérifiée à part, pas de bout en bout.
- Si la boîte enregistre le brouillon mais que sa réponse se perd, « Réessayer »
  en dépose un second : l'app ne supprime rien, le doublon reste à effacer à
  la main.
- La recherche sur le Web n'a été essayée que face à un faux service : ni le
  vrai outil, ni son prix réel, ni la qualité des résultats.
- Les étapes 2 et 3 n'ont toujours pas été essayées sur le téléphone.

## Passage au nouveau kit (ticket n° 2)
En trois morceaux, un essai sur le téléphone après la connexion et après les écrans :
- [x] Connexion du kit — version 0.4.25, **validée sur le téléphone le 31/12/2026** (« Ça marche »).
- [x] Fabrication commune (`gradle/commun/app.gradle`) : version, signature, journal, contrôle
  des traductions. L'app d'essai s'appelle maintenant « ….magnumpa.dev ».
- [x] Écrans et code communs — codés le 31/12/2026, utilisés sur le téléphone depuis le 01/01/2027 :
  À propos, Quoi de neuf (`CHANGELOG.md`, titres « ## X.Y — date » seulement), langue, bandeau,
  bouton flottant, écrans vides, fond des panneaux, dates, notifications.

Gardé dans l'app, faute d'équivalent dans le kit : les panneaux de choix avec une phrase sous
chaque choix et une note en bas (`Panneau.kt`), l'encadré de panne (`Encadre.kt`), le champ avec
aide et bouton (`Champ.kt`), et le coffre (`CoffreFort.kt`, dont le format ne doit pas changer).

Par l'utilisateur, le 31/12/2026 :
- La connexion à la main (identifiant et mot de passe d'application) est retirée.
- « Se déconnecter » retire aussi l'accès « Magnum P.A. » du Nextcloud.

Par Claude Code :
- `nextcloud/Connexion.kt` branche le pilote du kit sur le coffre de l'app : mêmes
  noms, même format, même clé. Le compte d'avant reste bon, et les passages
  automatiques le lisent comme toujours. Remplace `ConnexionNavigateur.kt`.
- L'écran « Compte Nextcloud » disparaît : la section « Compte » du kit est en tête
  des réglages. « Tester la connexion » part avec lui : « Faire le point » relit la
  liste, et l'accueil dit ce qui ne va pas.
- Accès refusé (401) : la carte « Se reconnecter » du kit, sur l'accueil. Le même
  compte garde sa liste et ses tâches.
- Le navigateur du téléphone s'ouvre à part, et non plus par-dessus l'app : on y
  revient soi-même après « Autoriser l'accès ».
- Les certificats installés à la main sur le téléphone sont acceptés, pour toutes
  les liaisons de l'app (décision de l'utilisateur du 30/12/2026, pour toutes ses apps).
- L'adresse du compte est maintenant celle que le Nextcloud annonce lui-même.

## Retours du premier essai (01/01/2027)
L'utilisateur, après avoir essayé l'app : la boîte dit « Connexion réussie » mais ses mails
n'arrivent pas (« aucun mail » ou un message d'erreur, il ne sait plus lequel) ; on ne comprend
pas où en est chaque tâche, ni que l'IA travaille, ni s'il y a quelque chose à faire.

Décidé par l'utilisateur :
- Chercher les mails **partout**, sauf la corbeille, les indésirables et les brouillons.
- Accueil en **une seule liste**, rangée par état (à toi, je m'en occupe, on attend), sans onglets.
- L'IA se met au travail **à l'ouverture de l'app aussi**, si quelque chose a changé pour une tâche,
  dans la limite d'appels du jour. (Abandonné le même jour, voir « Retours du deuxième essai ».)

- [x] La boîte mail — corrigée le 01/01/2027, **validée sur le téléphone** (« Ça marche »).
- [x] Les écrans, l'IA à l'ouverture, la correction de l'assistant et les pièces jointes — maquettes
  `09-clarte-*` validées, codés le 01/01/2027, **validés sur le téléphone** (« Ça marche »).

Décidé ensuite par l'utilisateur, sur maquettes :
- Une barre « Corrige-moi ou précise… » **toujours en bas d'une tâche**, même pendant que l'IA
  travaille ; le « + » à sa gauche ajoute un fichier, à la place du bouton flottant.
- Une remarque vaut **pour cette tâche**, jusqu'à « Retirer ».
- **Pièces jointes** : l'utilisateur les choisit, l'IA n'en coche aucune. L'app prévient si le mail dit
  « ci-joint » et que rien n'est joint. Un fichier pris sur le téléphone est **aussi rangé dans la
  tâche**, sur le Nextcloud, et lu au point suivant.

Décidé par Claude Code, à confirmer à l'usage :
- Deux cartes « À toi » qui n'étaient pas sur les maquettes : « À faire toi-même, hors de l'app »
  avec « C'est fait », et un brouillon déposé avec « C'est envoyé ». Les deux ajoutent une remarque.
- Une section « À suivre » pour les tâches où personne n'est attendu.
- Une remarque part vers l'IA hors des balises de données : c'est l'utilisateur qui parle. Les balises
  imitées dans un mail sont neutralisées. 500 caractères par remarque, 20 remarques par tâche.
- Pièces jointes : 18 Mo en tout. Si une seule manque, rien n'est déposé.
- L'analyse demande trois champs de plus : `etapes`, `attente`, `a_faire`. Chaque tâche est donc
  refaite une fois après la mise à jour.

Écarts avec le cahier des charges, décidés par l'utilisateur et reportés dans `CLAUDE.md` : plus de
sélecteur « À toi · Toutes », plus de bouton flottant « Ajouter un PDF ».

## Retours du deuxième essai (01/01/2027)
L'utilisateur ne veut plus que l'app se relance à chaque ouverture, et ne retrouvait plus la recherche
de mails d'une tâche, cachée dans « Détails ».

Décidé par l'utilisateur (annule « l'IA à l'ouverture » plus haut) :
- À l'ouverture, **rien du tout** : ni tâches, ni mails, ni Claude. Seulement « Faire le point ».
- Une section « Mails » complète **après le point**, d'après un croquis montré dans la question.
  Rendu : `maquettes/10-mails-clair.png` et `10-mails-sombre.png` (données fictives).

- [x] Codé le 01/01/2027, **validé sur le téléphone** le même jour (« Ça marche »).
  Fusionné ([auborddulit/magnum-pa#11](https://github.com/auborddulit/magnum-pa/pull/11)).

Décidé par Claude Code :
- Les passages prévus (lundi, ou le rythme choisi) restent : ils se coupent dans les réglages.
- Après un réglage changé (boîte, période), la boîte est relue, mais Claude n'est plus appelé.
- Rien ne se relançant tout seul, une tâche qui a changé depuis son point passe dans « Pas à jour »,
  avec « Ça a bougé depuis mon dernier point » (`Assistant.bougees`).
- Ce que le dernier passage n'a pas pu lire est gardé (`Pannes`, chiffré) : sans cela, un mot de passe
  refusé pendant le passage du lundi ne se serait plus vu à l'ouverture.
- Seule exception : si la toute première lecture de la liste choisie a été coupée, l'ouverture la
  refait, sans Claude. Sans elle, l'accueil resterait vide.
- L'attente de 6 heures après un point raté disparaît, avec la relance qu'elle freinait.

La boîte mail, ce qui n'allait pas et ce qui a changé (Claude Code) :
- Une recherche refusée par le serveur passait pour « aucun mail ». Elle se dit maintenant
  (`PanneMail.RECHERCHE_REFUSEE`), et « Enregistrer et tester » fait une vraie recherche.
- Une recherche ratée ou trop lente arrêtait la lecture de toutes les tâches suivantes. La lecture
  reprend à la suivante, et s'arrête après deux coupures de suite. Seules les tâches non lues
  (`Constat.ratees`) gardent leur dernier point ; les autres ont le leur.
- Chaque recherche se limite aux mails de la période, pour ne pas fouiller le texte de toute la
  boîte. L'attente d'une réponse passe de 45 à 60 secondes.
- Une boîte ajoutée pendant un passage n'était pas lue avant plusieurs heures : un passage suit.
- Autres dossiers : ouverts un par un, car une boîte n'accepte qu'une dizaine de liaisons. Un dossier
  de classement qui ne s'ouvre pas ou refuse la recherche est sauté sans le dire. Chez Gmail, seul
  « Tous les messages » est regardé en plus. Les dossiers à éviter se reconnaissent à leur rôle,
  sinon à leur nom.
- La cause exacte chez l'utilisateur n'est pas connue ; depuis la correction, il dit que ça marche.

## Écarts avec le kit, signalés à l'utilisateur
- Le kit demande un ticket et une demande de fusion par changement ; le cahier
  des charges, une demande de fusion par étape. Le cahier des charges passe avant.
- Le kit demande un compte rendu en trois lignes ; le cahier des charges, un
  compte rendu détaillé avec les gestes à tester. Idem.
- `BRANCHER-LE-KIT.md` cite une étiquette `v0.1.0` qui n'existe pas : le kit
  est fixé sur le commit 99a1211.
- Avec le texte du téléphone agrandi au maximum, deux composants du kit coupent
  leur texte : le nom de l'app dans l'en-tête de l'accueil (« Magnum P… ») et
  la case « Système » des sélecteurs. C'est à corriger dans le kit, pas ici.

## Questions en attente
- La règle du destinataire est stricte : si trop de brouillons deviennent
  « À qui dois-je écrire ? », la revoir avec l'utilisateur.
- Étape 2 : les liens d'une tâche restent quand on oublie la boîte ou le compte
  Nextcloud. Est-ce bien ce que l'utilisateur veut ?
- Modèle par défaut : Sonnet proposé pour la rédaction et les devis. À
  confirmer après les premiers essais (qualité et coût).
- Recherche sur le Web : faut-il pouvoir la relancer d'office à chaque
  passage pour certaines tâches, ou toujours à la main ?
- Métier, ton et signature de l'utilisateur : la réponse va dans l'app, jamais
  dans ce dépôt.

## Palette Conflent (31/12/2026)
- L'utilisateur a changé les six accents du kit pour toutes ses apps : Grenat,
  Abricot, Genêt, Sapin, Torrent, Gentiane. Un choix déjà fait devient celui qui
  le remplace (Prune → Grenat, Sarcelle → Torrent…). L'icône garde sa sarcelle.
- Les images de `maquettes/` montrent encore l'ancienne palette.
