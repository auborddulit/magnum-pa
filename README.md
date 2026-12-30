# Magnum P.A.

Une app Android qui sert d'assistant administratif : elle part d'une liste de tâches Nextcloud, retrouve les mails et les devis qui s'y rapportent et prépare des propositions de réponse, **sans service Google et sans jamais rien envoyer ni supprimer**.

*Il mène l'enquête sur ta paperasse.*

**En construction, étape par étape.** Le cahier des charges est dans [`CLAUDE.md`](CLAUDE.md), l'avancement dans [`SUIVI.md`](SUIVI.md), les écrans dans [`maquettes/`](maquettes), les changements dans [`CHANGELOG.md`](CHANGELOG.md).

## Ce qu'elle fait déjà

Étape 4 sur 4, en cours d'essai :
- tu ajoutes ton Nextcloud, tu choisis une liste de tâches, et l'app affiche les tâches à faire de cette liste. Rien n'y est créé, coché, renommé ni supprimé ;
- tu ajoutes ta boîte mail, puis tu relies chaque tâche à une personne, une entreprise ou un mot : l'app retrouve les mails qui s'y rapportent et les montre par conversation. Elle ne fait que lire : aucun mail n'est envoyé, déplacé, supprimé ni marqué comme lu ;
- tu ranges un PDF ou une photo dans une tâche, depuis l'app ou en le partageant depuis une app de scan. Il va dans `Assistant-IA/<tâche>/`, sur ton Nextcloud ;
- avec ta clé Claude, « Faire le point » prépare pour chaque tâche reliée un point d'avancement, une lecture des devis, des questions avec leurs réponses à toucher et des brouillons de mail, à lire et retoucher. L'app démarre en mode test : elle montre ce qu'elle écrirait dans la note de tes tâches, sans rien écrire ;
- « Déposer » met un brouillon dans le dossier Brouillons de ta boîte, seulement quand tu le touches. L'app n'envoie rien : tu relis et tu envoies depuis ton app de mail ;
- elle repasse toute seule, le lundi vers 12 h au départ (réglable, ou seulement à la main), et peut te prévenir par une notification qui ne montre que des chiffres ;
- à ta demande, tâche par tâche, elle cherche sur le Web des contacts professionnels. Chaque résultat est « à vérifier », avec la page d'où il vient ; rien n'est rattaché sans toi.

## Installer

Il faut Android 10 ou plus récent. Aucun service Google n'est nécessaire.

1. Ouvre la page [Releases](https://github.com/auborddulit/magnum-pa/releases/latest) du dépôt.
2. Télécharge `MagnumPA.apk`, puis ouvre-le pour l'installer.
3. Dans l'app, touche « Ajouter mon Nextcloud », écris l'adresse de ton Nextcloud, puis touche « Se connecter ». Ton navigateur s'ouvre : connecte-toi, puis touche « Autoriser l'accès ». L'app revient toute seule.

Si ton Nextcloud ne propose pas cette connexion, touche « Se connecter avec un mot de passe d'application ». Ce mot de passe se crée dans Nextcloud : Paramètres, Sécurité, « Créer un nouveau mot de passe d'application ».

Tant qu'aucune version n'est publiée, cette page est vide.

## Ce qu'elle fera

- Lire une liste de tâches dédiée dans Nextcloud Tâches.
- Retrouver dans la boîte mail les échanges liés à chaque tâche, d'après les contacts, noms de domaine et mots-clés que tu y rattaches.
- Lire les devis en PDF : pièces jointes, fichiers importés ou partagés depuis une app de scan.
- Chercher sur le Web, à ta demande, des contacts professionnels pour un projet.
- Proposer un point d'avancement, des brouillons de mail et des questions. Les brouillons arrivent dans le dossier Brouillons de la boîte : tu relis et tu envoies toi-même.

## Vie privée

**Aujourd'hui (étape 4)**, l'app se connecte, par une liaison chiffrée et vérifiée, à :
- ton Nextcloud, pour lire ta liste de tâches et pour ranger dans le dossier `Assistant-IA/` les PDF et photos que tu ajoutes toi-même. Hors du mode test, elle écrit aussi son bloc à la fin de la note de tes tâches, sans toucher à ton texte ;
- ta boîte mail, pour retrouver les mails liés à tes tâches, sans rien y modifier, et pour déposer un brouillon dans le dossier Brouillons quand tu touches « Déposer ». Elle n'envoie aucun mail ;
- **l'API Claude (Anthropic), seulement si tu ajoutes ta clé**, quand tu touches « Faire le point » ou que tu réponds à une question. Pour chaque tâche reliée partent son titre, sa note, le texte de ses mails liés, ses PDF et ses photos. **Ces données sortent du téléphone, et une partie vient d'autres personnes** : tes correspondants, tes fournisseurs. Une tâche sans lien et les mails que tu as écartés ne partent pas. Pour retoucher un brouillon, seuls ce brouillon et ta demande partent ;
- **la recherche sur le Web, coupée au départ et seulement à ta demande** : ce que tu écris dans ta demande, le titre de la tâche et ses mots-clés partent vers l'API Claude et le moteur de recherche qu'elle utilise. Jamais la note, un mail, un fichier ni l'adresse d'un contact. L'app le dit avant la première recherche, et te montre à chaque fois ce qui partira. Elle n'ouvre aucune page elle-même.

L'app le dit avant l'enregistrement de la clé, et de nouveau avant le premier envoi. Sans clé, elle affiche les tâches, les mails liés et les fichiers, sans proposition, et rien ne part vers Anthropic.

Les mails liés, les liens que tu poses, les points et les brouillons sont gardés chiffrés sur le téléphone. Un PDF que tu ouvres est prêté au lecteur de ton téléphone le temps de la lecture. En plus d'Internet, l'app demande de quoi faire ses passages toute seule (savoir s'il y a du réseau, reprendre après un redémarrage) et, si tu le veux, les notifications. La photo est prise par l'appareil photo de ton téléphone.

Un passage automatique ne fait rien de plus que « Faire le point » : il n'appelle Claude qu'après ton premier accord, ne dépose aucun brouillon et ne lance aucune recherche sur le Web. La notification ne montre que des chiffres, jamais un nom ni un objet de mail.

Pour te connecter à Nextcloud, elle ouvre la page de ton Nextcloud dans ton navigateur : le mot de passe de ton compte n'entre jamais dans l'app. Nextcloud lui remet un mot de passe d'application, que tu peux retirer quand tu veux (Paramètres, Sécurité, « Appareils et sessions », ligne « Magnum P.A. »). Ce mot de passe d'application, celui de ta boîte mail, ta clé Claude, tes consignes et tout ce qui est gardé sur le téléphone sont chiffrés, et ne font partie d'aucune sauvegarde.

La clé Claude est stockée sur le téléphone : c'est acceptable pour un usage personnel, pas pour une application distribuée à d'autres.

## Licence

GPL-3.0 ou ultérieure. Le dessin de `branding/arcticons/` est sous licence [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.fr), comme les icônes Arcticons. Le look vient du [kit graphisme](https://github.com/auborddulit/kit-graphisme-app) (MIT, police Outfit sous SIL Open Font License).

Application personnelle et non officielle, sans lien avec la série télévisée dont le nom s'amuse.

---

## English

An Android app that works as an administrative assistant: it starts from a Nextcloud task list, finds the related emails and quotes, and drafts replies, with no Google services, and without ever sending or deleting anything.

*On the case of your paperwork.*

Work in progress, step 3 of 4: you sign in to your Nextcloud through your browser (your password never enters the app), choose a task list, and the app shows the tasks to do in it. You add your mailbox and link each task to a person, a company or a word: the app finds the related emails, read only (nothing is sent, moved, deleted or marked as read). You can file a PDF or a photo under a task, in `Assistant-IA/<task>/` on your Nextcloud. With your own Claude key, “Check in” prepares for each linked task a status, a reading of the quotes, questions with answers to tap, and email drafts to read, adjust and copy. For each linked task its title, note, linked emails' text, PDFs and photos are then sent to the Claude API (Anthropic): this data leaves the phone, and part of it comes from other people. Without a key nothing goes to Anthropic. The app starts in test mode: it shows what it would write in your tasks' notes without writing anything. Install `MagnumPA.apk` from the [Releases](https://github.com/auborddulit/magnum-pa/releases/latest) page once a version is published (Android 10 or later, no Google services needed). License: GPL-3.0 or later.
