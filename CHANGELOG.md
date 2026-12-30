# Journal des changements · Changelog

## 0.2 — 2026-12-30 · étape 2, les mails et les PDF

### Français
- Tu ajoutes ta boîte mail avec trois champs : adresse, mot de passe, serveur. L'app ne fait que lire : elle n'envoie, ne déplace et ne supprime aucun mail, et n'en marque aucun comme lu.
- L'accueil met en haut les tâches « À relier ». Pour chacune, les mots de son titre que ta boîte connaît se touchent d'un geste (« + assurance · 4 mails »), et « Relier… » ouvre « Qui s'en occupe ? » : écris un nom, une adresse ou un mot, la boîte propose des personnes, leur entreprise et le nombre de mails.
- Une tâche reliée montre ses mails par conversation, ceux qui t'ont écrit sur le sujet (à rattacher d'un geste), et ses PDF et photos. Une conversation se lit dans l'app ; « Écarter » la retire de la tâche sans rien toucher dans ta boîte, et s'annule.
- « Ajouter » range une photo prise tout de suite ou un fichier du téléphone dans `Assistant-IA/<tâche>/`, sur ton Nextcloud. Un PDF ou une photo partagé depuis une autre app ouvre « Pour quelle tâche ? ».
- L'app n'écrit nulle part ailleurs dans tes fichiers, ne remplace jamais un fichier existant, et ne demande toujours aucune autre permission qu'Internet.
- Réglages : dossier des PDF, boîte mail, dossier des envoyés, période de recherche (30 jours à 1 an).
- Toujours sans IA : rien ne sort du téléphone, à part vers ton Nextcloud et ta boîte mail.

### English
- You add your mailbox with three fields: address, password, server. The app only reads: it sends, moves and deletes no email, and marks none as read.
- The home screen puts tasks “To link” at the top. For each, the words of its title that your mailbox knows can be tapped (“+ insurance · 4 emails”), and “Link…” opens “Who's handling it?”: write a name, an address or a word, and the mailbox suggests people, their company and how many emails.
- A linked task shows its emails by conversation, the people who wrote to you about it (one tap to attach), and its PDFs and photos. A conversation is read inside the app; “Set aside” removes it from the task without touching your mailbox, and can be undone.
- “Add” files a photo taken on the spot or a file from the phone in `Assistant-IA/<task>/`, on your Nextcloud. A PDF or photo shared from another app opens “For which task?”.
- The app writes nowhere else in your files, never replaces an existing file, and still asks for no permission other than Internet.
- Settings: PDF folder, mailbox, sent folder, search period (30 days to 1 year).
- Still no AI: nothing leaves the phone, except to your Nextcloud and your mailbox.

## 0.1 — 2026-12-29 · étape 1, les tâches

### Français
- Première version : tu écris l'adresse de ton Nextcloud et tu touches « Se connecter ». Ton navigateur s'ouvre sur ton Nextcloud, tu t'y connectes comme d'habitude et tu autorises l'accès : ton mot de passe n'entre jamais dans l'app. Tu choisis ensuite la liste de tâches à suivre.
- En secours, tu peux aussi te connecter avec un mot de passe d'application créé à la main dans Nextcloud.
- L'accueil montre les tâches à faire de cette liste, les plus pressées d'abord, avec le début de leur note et leur échéance. Toucher une tâche l'ouvre en entier.
- « Faire le point » relit la liste. Sans réseau, les dernières tâches lues restent affichées, et l'app dit quoi faire.
- Tout est en lecture seule : l'app ne crée, ne coche, ne renomme et ne supprime rien dans ton Nextcloud.
- Le mot de passe d'application et les tâches gardées sur le téléphone sont chiffrés. La liaison est toujours chiffrée, et rien ne part vers un autre serveur que le tien.
- Thème, couleur d'accent et langue (français ou anglais) dans les réglages.

### English
- First version: you type your Nextcloud address and tap “Sign in”. Your browser opens on your Nextcloud, you sign in as usual and grant access: your password never enters the app. Then you choose the task list to follow.
- As a fallback, you can also sign in with an app password created by hand in Nextcloud.
- The home screen shows the tasks to do in that list, the most urgent first, with the start of their note and their due date. Tap a task to open it in full.
- “Check in” reads the list again. Without a connection, the last tasks read stay on screen, and the app says what to do.
- Everything is read only: the app creates, ticks, renames and deletes nothing in your Nextcloud.
- The app password and the tasks kept on the phone are encrypted. The link is always encrypted, and nothing goes to any server but yours.
- Theme, accent colour and language (French or English) in the settings.
