# Magnum P.A.

Une app Android qui sert d'assistant administratif : elle part d'une liste de tâches Nextcloud, retrouve les mails et les devis qui s'y rapportent et prépare des propositions de réponse, **sans service Google et sans jamais rien envoyer ni supprimer**.

*Il mène l'enquête sur ta paperasse.*

**En construction, étape par étape.** Le cahier des charges est dans [`CLAUDE.md`](CLAUDE.md), l'avancement dans [`SUIVI.md`](SUIVI.md), les écrans dans [`maquettes/`](maquettes), les changements dans [`CHANGELOG.md`](CHANGELOG.md).

## Ce qu'elle fait déjà

Étape 1 sur 4 : tu ajoutes ton Nextcloud, tu choisis une liste de tâches, et l'app affiche les tâches à faire de cette liste. Tout est en lecture seule : rien n'est créé, coché, renommé ni supprimé dans ton Nextcloud.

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

**Aujourd'hui (étape 1)**, l'app ne se connecte qu'à ton Nextcloud, par une liaison chiffrée, pour lire ta liste de tâches. Rien n'est envoyé ailleurs. Pour te connecter, elle ouvre la page de ton Nextcloud dans ton navigateur : le mot de passe de ton compte n'entre jamais dans l'app. Nextcloud lui remet un mot de passe d'application, que tu peux retirer quand tu veux (Paramètres, Sécurité, « Appareils et sessions », ligne « Magnum P.A. »). Ce mot de passe d'application et les tâches gardées sur le téléphone sont chiffrés, et ne font partie d'aucune sauvegarde.

**Ensuite**, l'app se connectera aussi à la boîte mail que tu règles, et, seulement avec ta clé et ton accord, à l'API Claude (Anthropic). Pour chaque tâche reliée, le titre, la note, le texte des mails liés et les PDF rattachés lui seront envoyés. Pour une recherche sur le Web, seuls ta demande, le titre de la tâche et ses mots-clés partent. **Ces données sortent du téléphone.**

## Licence

GPL-3.0 ou ultérieure. Le dessin de `branding/arcticons/` est sous licence [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.fr), comme les icônes Arcticons. Le look vient du [kit graphisme](https://github.com/auborddulit/kit-graphisme-app) (MIT, police Outfit sous SIL Open Font License).

Application personnelle et non officielle, sans lien avec la série télévisée dont le nom s'amuse.

---

## English

An Android app that works as an administrative assistant: it starts from a Nextcloud task list, finds the related emails and quotes, and drafts replies, with no Google services, and without ever sending or deleting anything.

*On the case of your paperwork.*

Work in progress, step 1 of 4: you sign in to your Nextcloud through your browser (your password never enters the app), choose a task list, and the app shows the tasks to do in it, read only. For now the app only connects to your Nextcloud, over an encrypted link; nothing is sent anywhere else. Install `MagnumPA.apk` from the [Releases](https://github.com/auborddulit/magnum-pa/releases/latest) page once a version is published (Android 10 or later, no Google services needed). License: GPL-3.0 or later.
