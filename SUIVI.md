# Suivi

## Étapes
- [x] 1. Les tâches : projet avec le kit, connexion à Nextcloud, affichage des
  tâches — codée le 29/12/2026, **validée sur le téléphone le 30/12/2026**
  (« Ça marche », avec l'APK d'essai de la branche
  `claude/gallant-ptolemy-uz1tfd`). Clé de signature en place le 30/12/2026.
- [ ] 2. Les mails et les PDF : boîte mail, liens, contacts trouvés, import et
  partage de PDF, rangement dans `Assistant-IA/`
- [ ] 3. L'assistant : IA en mode test, questions et réponses, note de la tâche
- [ ] 4. L'autonomie : dépôt des brouillons, passage du lundi, notification,
  recherche sur le Web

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
  le bandeau. L'app relit aussi la liste, sans rien annoncer, à chaque ouverture.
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
- Modèle par défaut : Sonnet proposé pour la rédaction et les devis. À
  confirmer après les premiers essais (qualité et coût).
- Recherche sur le Web : faut-il pouvoir la relancer d'office à chaque
  passage pour certaines tâches, ou toujours à la main ?
- Métier, ton et signature de l'utilisateur : la réponse va dans l'app, jamais
  dans ce dépôt.
