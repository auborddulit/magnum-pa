# Magnum P.A.

Une app Android qui sert d'assistant administratif : elle part d'une liste de tâches Nextcloud, retrouve les mails et les devis qui s'y rapportent et prépare des propositions de réponse, **sans service Google et sans jamais rien envoyer ni supprimer**.

*Il mène l'enquête sur ta paperasse.*

**En construction, étape par étape.** Le cahier des charges est dans [`CLAUDE.md`](CLAUDE.md), l'avancement dans [`SUIVI.md`](SUIVI.md), les écrans dans [`maquettes/`](maquettes), les changements dans [`CHANGELOG.md`](CHANGELOG.md).

## Ce qu'elle fait déjà

Étape 2 sur 4 :
- tu ajoutes ton Nextcloud, tu choisis une liste de tâches, et l'app affiche les tâches à faire de cette liste. Rien n'y est créé, coché, renommé ni supprimé ;
- tu ajoutes ta boîte mail, puis tu relies chaque tâche à une personne, une entreprise ou un mot : l'app retrouve les mails qui s'y rapportent et les montre par conversation. Elle ne fait que lire : aucun mail n'est envoyé, déplacé, supprimé ni marqué comme lu ;
- tu ranges un PDF ou une photo dans une tâche, depuis l'app ou en le partageant depuis une app de scan. Il va dans `Assistant-IA/<tâche>/`, sur ton Nextcloud, le seul endroit de tes fichiers où l'app écrit.

Pas encore d'IA : cela vient à l'étape 3.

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

**Aujourd'hui (étape 2)**, l'app se connecte à deux endroits, par une liaison chiffrée et vérifiée, et à rien d'autre :
- ton Nextcloud, pour lire ta liste de tâches et pour ranger dans le dossier `Assistant-IA/` les PDF et photos que tu ajoutes toi-même ;
- ta boîte mail, pour retrouver les mails liés à tes tâches, en lecture seule.

Les mails liés et les liens que tu poses sont gardés chiffrés sur le téléphone. Un PDF que tu ouvres est prêté au lecteur de ton téléphone le temps de la lecture. L'app ne demande aucune permission autre qu'Internet : la photo est prise par l'appareil photo de ton téléphone.

Pour te connecter à Nextcloud, elle ouvre la page de ton Nextcloud dans ton navigateur : le mot de passe de ton compte n'entre jamais dans l'app. Nextcloud lui remet un mot de passe d'application, que tu peux retirer quand tu veux (Paramètres, Sécurité, « Appareils et sessions », ligne « Magnum P.A. »). Ce mot de passe d'application, celui de ta boîte mail et tout ce qui est gardé sur le téléphone sont chiffrés, et ne font partie d'aucune sauvegarde.

**Ensuite**, l'app se connectera aussi, seulement avec ta clé et ton accord, à l'API Claude (Anthropic). Pour chaque tâche reliée, le titre, la note, le texte des mails liés et les PDF rattachés lui seront envoyés. Pour une recherche sur le Web, seuls ta demande, le titre de la tâche et ses mots-clés partent. **Ces données sortent du téléphone.**

## Licence

GPL-3.0 ou ultérieure. Le dessin de `branding/arcticons/` est sous licence [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.fr), comme les icônes Arcticons. Le look vient du [kit graphisme](https://github.com/auborddulit/kit-graphisme-app) (MIT, police Outfit sous SIL Open Font License).

Application personnelle et non officielle, sans lien avec la série télévisée dont le nom s'amuse.

---

## English

An Android app that works as an administrative assistant: it starts from a Nextcloud task list, finds the related emails and quotes, and drafts replies, with no Google services, and without ever sending or deleting anything.

*On the case of your paperwork.*

Work in progress, step 2 of 4: you sign in to your Nextcloud through your browser (your password never enters the app), choose a task list, and the app shows the tasks to do in it. You add your mailbox and link each task to a person, a company or a word: the app finds the related emails, read only (nothing is sent, moved, deleted or marked as read). You can file a PDF or a photo under a task, in `Assistant-IA/<task>/` on your Nextcloud, the only place in your files the app writes to. For now the app only connects to your Nextcloud and your mailbox, over encrypted links; nothing is sent anywhere else, and there is no AI yet. Install `MagnumPA.apk` from the [Releases](https://github.com/auborddulit/magnum-pa/releases/latest) page once a version is published (Android 10 or later, no Google services needed). License: GPL-3.0 or later.
