# AR Snake & Ladder

A futuristic 3D holographic **Snake & Ladder** game, available both as a **live browser web app** (in [`docs/`](docs/)) and as an **Android ARCore app** (in [`app/`](app/)).

## Live Website (GitHub Pages)

Once published with GitHub Pages, the game runs live at:
`https://yoga-dharshini.github.io/SnakeAndLadder/`

### Web Features
- **Interactive 3D WebGL Board** powered by Three.js with the 10×10 boustrophedon grid, 3D gold ladders, sculpted colorful snakes, floating holographic particles, 3D tumbling dice, and glowing player tokens.
- **2-Player Pass & Play** or **vs AI Bot** mode.
- **AR Camera Mode** using your device camera behind the transparent 3D board.
- **Web Audio Sound Effects** (dice rattle, step hops, ladder chime, snake slide, victory fanfare) with mute toggle.

### Publishing to GitHub Pages
1. Commit and push this repository to `main`.
2. In your GitHub repository, open **Settings → Pages**.
3. Under **Build and deployment → Source**, choose **GitHub Actions** (uses [`.github/workflows/pages.yml`](.github/workflows/pages.yml)) or **Deploy from a branch** (`main` / `/docs`).

### Local Preview
Serve the `docs/` folder with any static HTTP server:
```bash
python -m http.server 8080 --directory docs
```
Then open `http://localhost:8080`.
