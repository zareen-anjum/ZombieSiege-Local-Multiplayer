import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.sound.sampled.*;
import javax.swing.*;

/**
 * ZOMBIE SIEGE - Top-down survival shooter (Java Swing, no external files needed)
 * Compile: javac ZombieSiege.java   Run: java ZombieSiege
 */
public class ZombieSiege extends JPanel implements ActionListener, KeyListener, MouseListener, MouseMotionListener {

    static final int W = GameConfig.W, H = GameConfig.H, WW = GameConfig.WW, WH = GameConfig.WH;
    static final double PR = GameConfig.PLAYER_RADIUS;
    static final double[] DHP = GameConfig.DHP, DDMG = GameConfig.DDMG, DCNT = GameConfig.DCNT;
    static final String[] DNAME = GameConfig.DNAME;

    // ------------------------------------------------------------ sound


    // ------------------------------------------------------------ entities








    // ------------------------------------------------------------ state
    final Random rnd = new Random();
    final javax.swing.Timer timer = new javax.swing.Timer(15, this);
    long last = System.nanoTime();
    State state = State.MENU;
    int difficulty = 1, highScore = 0;
    boolean[] keys = new boolean[512];
    int mx = W / 2, my = H / 2;
    boolean mouseDown, clickShot;

    double px, py, php, pmax, stamina, angle, shieldT, speedT, dmgT, flash, hurtT, meleeCd, swingT, fireT, reloadT, gCd;
    boolean exhausted;
    String[] playerNames = {"Player 1", "Player 2", "Player 3", "Player 4"};
    final LocalPlayer[] localPlayers = new LocalPlayer[3]; // P2-P4; P1 uses the original full-featured player state.
    final Color[] playerColors = {new Color(60,115,180), new Color(220,145,55), new Color(80,190,130), new Color(180,110,210)};
    int curW, grenades, dmgLevel;
    double dmgMult;
    Weapon[] weapons;
    boolean[] unlocked;

    int wave, toSpawn, kills, score, cash, combo;
    double comboT, spawnT, breakT, announceT, gameT, shake, nukeFlash, camX, camY;
    String announce = "";
    boolean waveActive, newHigh;

    final List<Zombie> zs = new ArrayList<>();
    final List<Bullet> bs = new ArrayList<>();
    final List<Grenade> gs = new ArrayList<>();
    final List<Pickup> pks = new ArrayList<>();
    final List<Particle> ps = new ArrayList<>();
    final List<FloatingText> fts = new ArrayList<>();
    final List<float[]> decals = new ArrayList<>();
    final List<Rectangle2D.Double> obs = new ArrayList<>();

    static final Path HS = Paths.get("zombie_siege_highscore.txt");
    static final Font F12 = new Font("Arial", Font.BOLD, 12), F16 = new Font("Arial", Font.BOLD, 16),
            F20 = new Font("Arial", Font.BOLD, 20), F34 = new Font("Arial", Font.BOLD, 34),
            F80 = new Font("Impact", Font.BOLD, 84);

    ZombieSiege() {
        setPreferredSize(new Dimension(W, H));
        setFocusable(true);
        addKeyListener(this);
        addMouseListener(this);
        addMouseMotionListener(this);
        addFocusListener(new FocusAdapter() {
            public void focusLost(FocusEvent e) {
                Arrays.fill(keys, false);
                mouseDown = false;
                if (state == State.PLAYING) state = State.PAUSED;
            }
        });
        setCursor(Toolkit.getDefaultToolkit().createCustomCursor(
                new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), new Point(0, 0), "blank"));
        try { highScore = Integer.parseInt(Files.readString(HS).trim()); } catch (Exception e) { highScore = 0; }
    }

    // ------------------------------------------------------------ game setup
    void newGame() {
        if (!askPlayerNames()) { state = State.MENU; return; }
        zs.clear(); bs.clear(); gs.clear(); pks.clear(); ps.clear(); fts.clear(); decals.clear();
        px = WW / 2.0; py = WH / 2.0;
        localPlayers[0] = new LocalPlayer(WW / 2.0 - 65, WH / 2.0 - 65, playerNames[1], playerColors[1]);
        localPlayers[1] = new LocalPlayer(WW / 2.0 + 65, WH / 2.0 - 65, playerNames[2], playerColors[2]);
        localPlayers[2] = new LocalPlayer(WW / 2.0, WH / 2.0 + 75, playerNames[3], playerColors[3]);
        pmax = 100; php = 100; stamina = 100; exhausted = false;
        shieldT = speedT = dmgT = flash = hurtT = meleeCd = swingT = fireT = reloadT = gCd = 0;
        grenades = 2; dmgMult = 1; dmgLevel = 0; curW = 0;
        weapons = new Weapon[]{
            new Weapon("PISTOL", 26, 1, 0.26, 0.03, 12, 84, 180, 1.0, 950, false, 2.5, 0, SoundManager.PISTOL),
            new Weapon("SHOTGUN", 15, 8, 0.85, 0.22, 6, 24, 60, 1.7, 820, false, 7, 0, SoundManager.SHOTGUN),
            new Weapon("RIFLE", 22, 1, 0.09, 0.06, 30, 90, 240, 1.8, 1150, true, 1.6, 1, SoundManager.RIFLE)};
        unlocked = new boolean[]{true, false, false};
        wave = 0; kills = 0; score = 0; cash = 100; combo = 0; comboT = 0; gameT = 0; shake = 0; nukeFlash = 0;
        waveActive = false; breakT = 4; toSpawn = 0; newHigh = false;
        announce("GET READY!");
        obs.clear();
        int tries = 0;
        while (obs.size() < 30 && tries++ < 600) {
            double w = 60 + rnd.nextInt(140), h = 60 + rnd.nextInt(140);
            double x = 100 + rnd.nextDouble() * (WW - 200 - w), y = 100 + rnd.nextDouble() * (WH - 200 - h);
            Rectangle2D.Double r = new Rectangle2D.Double(x, y, w, h);
            if (r.intersects(WW / 2.0 - 280, WH / 2.0 - 280, 560, 560)) continue;
            boolean bad = false;
            for (Rectangle2D.Double o : obs)
                if (new Rectangle2D.Double(o.x - 90, o.y - 90, o.width + 180, o.height + 180).intersects(r)) { bad = true; break; }
            if (!bad) obs.add(r);
        }
        camX = px - W / 2.0; camY = py - H / 2.0;
        state = State.PLAYING;
    }

    boolean askPlayerNames() {
        JPanel panel = new JPanel(new GridLayout(4, 2, 8, 8));
        JTextField[] fields = new JTextField[4];
        for (int i = 0; i < 4; i++) {
            panel.add(new JLabel("Player " + (i + 1) + " name:"));
            fields[i] = new JTextField(playerNames[i], 14);
            panel.add(fields[i]);
        }
        int result = JOptionPane.showConfirmDialog(this, panel, "Enter all four player names",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return false;
        for (int i = 0; i < 4; i++) {
            String n = fields[i].getText().trim();
            playerNames[i] = n.isEmpty() ? "Player " + (i + 1) : n.substring(0, Math.min(14, n.length()));
        }
        return true;
    }

    static final class LocalPlayer {
        double x, y, hp = 100, angle = -Math.PI / 2, fireCd = 0, hitCd = 0;
        String name; Color color; boolean alive = true;
        LocalPlayer(double x, double y, String name, Color color) {
            this.x=x; this.y=y; this.name=name; this.color=color;
        }
    }

    void updateLocalPlayers(double dt) {
        int[][] moveKeys = {
            {KeyEvent.VK_UP, KeyEvent.VK_DOWN, KeyEvent.VK_LEFT, KeyEvent.VK_RIGHT},
            {KeyEvent.VK_I, KeyEvent.VK_K, KeyEvent.VK_J, KeyEvent.VK_L},
            {KeyEvent.VK_NUMPAD8, KeyEvent.VK_NUMPAD5, KeyEvent.VK_NUMPAD4, KeyEvent.VK_NUMPAD6}
        };
        int[] fireKeys = {KeyEvent.VK_CONTROL, KeyEvent.VK_U, KeyEvent.VK_NUMPAD0};
        for (int i = 0; i < localPlayers.length; i++) {
            LocalPlayer p = localPlayers[i];
            if (p == null || !p.alive) continue;
            int[] mk = moveKeys[i];
            double dx = (keys[mk[3]] ? 1 : 0) - (keys[mk[2]] ? 1 : 0);
            double dy = (keys[mk[1]] ? 1 : 0) - (keys[mk[0]] ? 1 : 0);
            boolean moving = dx != 0 || dy != 0;
            if (moving) {
                double len = Math.hypot(dx, dy); dx /= len; dy /= len;
                p.angle = Math.atan2(dy, dx);
                double[] pos = resolve(p.x + dx * 205 * dt, p.y + dy * 205 * dt, PR);
                p.x = pos[0]; p.y = pos[1];
            }
            p.fireCd = Math.max(0, p.fireCd - dt);
            p.hitCd = Math.max(0, p.hitCd - dt);
            if (keys[fireKeys[i]] && p.fireCd <= 0) {
                p.fireCd = 0.24;
                double a = p.angle;
                bs.add(new Bullet(p.x + Math.cos(a)*25, p.y + Math.sin(a)*25,
                        Math.cos(a)*850, Math.sin(a)*850, 28, false, 0));
                burst(p.x + Math.cos(a)*25, p.y + Math.sin(a)*25, 2, 100,
                        new Color(255,220,120), 0.12, 2);
                SoundManager.play(SoundManager.PISTOL);
            }
        }
        boolean allDead = php <= 0;
        for (LocalPlayer p : localPlayers) if (p != null && p.alive) allDead = false;
        if (allDead && state == State.PLAYING) {
            state = State.OVER;
            if (score > highScore) {
                highScore = score; newHigh = true;
                try { Files.writeString(HS, "" + highScore); } catch (Exception ignored) {}
            }
        }
    }

    LocalPlayer nearestLocalPlayer(double x, double y) {
        LocalPlayer best = null; double bestD = Double.MAX_VALUE;
        for (LocalPlayer p : localPlayers) if (p != null && p.alive) {
            double d = Math.hypot(p.x-x, p.y-y);
            if (d < bestD) { bestD=d; best=p; }
        }
        return best;
    }
    double nearestPlayerX(double x, double y) {
        LocalPlayer p = nearestLocalPlayer(x,y);
        if (p == null || Math.hypot(px-x,py-y) < Math.hypot(p.x-x,p.y-y)) return px;
        return p.x;
    }
    double nearestPlayerY(double x, double y) {
        LocalPlayer p = nearestLocalPlayer(x,y);
        if (p == null || Math.hypot(px-x,py-y) < Math.hypot(p.x-x,p.y-y)) return py;
        return p.y;
    }
    void damageNearestPlayer(double x, double y, double damage) {
        LocalPlayer p = nearestLocalPlayer(x,y);
        double d1 = Math.hypot(px-x,py-y);
        if (p == null || d1 <= Math.hypot(p.x-x,p.y-y)) { hurtPlayer(damage); return; }
        if (p.hitCd <= 0) {
            p.hp = Math.max(0, p.hp-damage); p.hitCd=0.8;
            if (p.hp <= 0) p.alive=false;
        }
    }

    void announce(String s) { announce = s; announceT = 3; }

    Zombie mk(ZType t, double x, double y) {
        Zombie z = new Zombie();
        z.t = t; z.x = x; z.y = y;
        double hpS = (1 + wave * 0.08) * DHP[difficulty];
        switch (t) {
            case WALKER: z.hp = 60; z.speed = 70; z.r = 16; z.dmg = 10; z.pts = 10; break;
            case RUNNER: z.hp = 35; z.speed = 150; z.r = 13; z.dmg = 8; z.pts = 15; break;
            case TANK: z.hp = 260; z.speed = 52; z.r = 24; z.dmg = 22; z.pts = 40; break;
            case SPITTER: z.hp = 50; z.speed = 80; z.r = 15; z.dmg = 0; z.pts = 25; break;
            default: z.hp = 1100 + wave * 80; z.speed = 85; z.r = 40; z.dmg = 35; z.pts = 500; break;
        }
        z.hp *= hpS; z.maxHp = z.hp;
        z.speed *= (0.9 + rnd.nextDouble() * 0.2) * (1 + Math.min(wave, 20) * 0.01);
        z.spitT = 1 + rnd.nextDouble() * 2; z.specT = 4;
        return z;
    }

    boolean inObstacle(double x, double y, double pad) {
        for (Rectangle2D.Double o : obs)
            if (x > o.x - pad && x < o.x + o.width + pad && y > o.y - pad && y < o.y + o.height + pad) return true;
        return false;
    }

    boolean spawn(ZType t) {
        for (int i = 0; i < 40; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = 650 + rnd.nextDouble() * 350;
            double x = px + Math.cos(a) * d, y = py + Math.sin(a) * d;
            if (x < 40 || y < 40 || x > WW - 40 || y > WH - 40 || inObstacle(x, y, 40)) continue;
            zs.add(mk(t, x, y));
            return true;
        }
        return false;
    }

    ZType pickType() {
        double wr = 100, ru = wave >= 2 ? 30 + 3 * wave : 0, ta = wave >= 4 ? 8 + 2 * wave : 0, sp = wave >= 3 ? 12 + 2 * wave : 0;
        double r = rnd.nextDouble() * (wr + ru + ta + sp);
        if (r < wr) return ZType.WALKER;
        r -= wr; if (r < ru) return ZType.RUNNER;
        r -= ru; if (r < ta) return ZType.TANK;
        return ZType.SPITTER;
    }

    void startWave() {
        wave++;
        waveActive = true;
        boolean boss = wave % 5 == 0;
        toSpawn = (int) ((6 + wave * 3.5) * DCNT[difficulty] * (boss ? 0.6 : 1));
        spawnT = 1;
        String msg = "WAVE " + wave;
        if (wave == 2) { unlocked[1] = true; msg += "  -  SHOTGUN UNLOCKED (2)"; }
        if (wave == 3) { unlocked[2] = true; msg += "  -  RIFLE UNLOCKED (3)"; }
        if (boss) { spawn(ZType.BOSS); msg += "  -  BOSS!"; SoundManager.play(SoundManager.GROWL); }
        announce(msg);
    }

    // ------------------------------------------------------------ update
    @Override public void actionPerformed(ActionEvent e) {
        long now = System.nanoTime();
        double dt = Math.min(0.05, (now - last) / 1e9);
        last = now;
        update(dt);
        repaint();
    }

    void update(double dt) {
        if (state != State.PLAYING) return;
        gameT += dt;
        updatePlayer(dt);
        updateLocalPlayers(dt);
        updateWave(dt);
        updateBullets(dt);
        updateGrenades(dt);
        updateZombies(dt);
        updatePickups(dt);
        updateFx(dt);
        double cx = px, cy = py; int aliveCount = 1;
        for (LocalPlayer lp : localPlayers) if (lp != null && lp.alive) { cx += lp.x; cy += lp.y; aliveCount++; }
        cx /= aliveCount; cy /= aliveCount;
        double tx = cx - W / 2.0, ty = cy - H / 2.0;
        double k = Math.min(1, 8 * dt);
        camX += (tx - camX) * k; camY += (ty - camY) * k;
        camX = Math.max(0, Math.min(WW - W, camX)); camY = Math.max(0, Math.min(WH - H, camY));
    }

    double[] resolve(double x, double y, double r) {
        for (int it = 0; it < 2; it++)
            for (Rectangle2D.Double o : obs) {
                double cx = Math.max(o.x, Math.min(x, o.x + o.width)), cy = Math.max(o.y, Math.min(y, o.y + o.height));
                double dx = x - cx, dy = y - cy, d2 = dx * dx + dy * dy;
                if (d2 < r * r) {
                    if (d2 > 0.0001) { double d = Math.sqrt(d2); x = cx + dx / d * r; y = cy + dy / d * r; }
                    else {
                        double l = x - o.x, rr = o.x + o.width - x, t = y - o.y, b = o.y + o.height - y;
                        double m = Math.min(Math.min(l, rr), Math.min(t, b));
                        if (m == l) x = o.x - r; else if (m == rr) x = o.x + o.width + r;
                        else if (m == t) y = o.y - r; else y = o.y + o.height + r;
                    }
                }
            }
        x = Math.max(r, Math.min(WW - r, x)); y = Math.max(r, Math.min(WH - r, y));
        return new double[]{x, y};
    }

    void updatePlayer(double dt) {
        double dx = 0, dy = 0;
        if (keys[KeyEvent.VK_W]) dy -= 1;
        if (keys[KeyEvent.VK_S]) dy += 1;
        if (keys[KeyEvent.VK_A]) dx -= 1;
        if (keys[KeyEvent.VK_D]) dx += 1;
        boolean moving = dx != 0 || dy != 0;
        if (moving) { double l = Math.hypot(dx, dy); dx /= l; dy /= l; angle = Math.atan2(dy, dx); }
        boolean sprint = keys[KeyEvent.VK_SHIFT] && moving && !exhausted && stamina > 0;
        if (sprint) { stamina -= 32 * dt; if (stamina <= 0) { stamina = 0; exhausted = true; } }
        else { stamina = Math.min(100, stamina + (moving ? 16 : 26) * dt); if (exhausted && stamina > 25) exhausted = false; }
        double sp = 220 * (sprint ? 1.6 : 1) * (speedT > 0 ? 1.3 : 1);
        double[] p = resolve(px + dx * sp * dt, py + dy * sp * dt, PR);
        px = p[0]; py = p[1];
        if (!moving && (mouseDown || clickShot)) angle = Math.atan2(my + camY - py, mx + camX - px);

        shieldT -= dt; speedT -= dt; dmgT -= dt; fireT -= dt; meleeCd -= dt; swingT -= dt; flash -= dt; gCd -= dt;
        Weapon w = weapons[curW];
        if (reloadT > 0) {
            reloadT -= dt;
            if (reloadT <= 0) {
                int take = Math.min(w.magSize - w.mag, w.reserve);
                w.mag += take; w.reserve -= take;
            }
        } else {
            boolean want = w.auto ? mouseDown : clickShot;
            if (want && fireT <= 0) {
                if (w.mag > 0) fire(w);
                else if (w.reserve > 0) startReload();
                else { SoundManager.play(SoundManager.CLICK); fireT = 0.3; }
                clickShot = false;
            }
            if (w.mag == 0 && w.reserve > 0) startReload();
        }
        if (!mouseDown) clickShot = false;
    }

    void startReload() {
        Weapon w = weapons[curW];
        if (reloadT > 0 || w.mag >= w.magSize || w.reserve <= 0) return;
        reloadT = w.reload;
        SoundManager.play(SoundManager.RELOAD);
    }

    void fire(Weapon w) {
        w.mag--; fireT = w.delay; flash = 0.06;
        double m = dmgMult * (dmgT > 0 ? 2 : 1);
        for (int i = 0; i < w.pellets; i++) {
            double a = angle + (rnd.nextDouble() - 0.5) * 2 * w.spread;
            double s = w.speed * (0.92 + rnd.nextDouble() * 0.16);
            bs.add(new Bullet(px + Math.cos(angle) * 30, py + Math.sin(angle) * 30, Math.cos(a) * s, Math.sin(a) * s, w.dmg * m, false, w.pierce));
        }
        shake = Math.min(10, shake + w.recoil);
        burst(px + Math.cos(angle) * 28, py + Math.sin(angle) * 28, 3, 120, new Color(255, 220, 120), 0.15, 3);
        SoundManager.play(w.snd);
    }

    void melee() {
        if (meleeCd > 0) return;
        meleeCd = 0.55; swingT = 0.15; SoundManager.play(SoundManager.SWING);
        double m = dmgMult * (dmgT > 0 ? 2 : 1);
        for (Zombie z : zs) {
            double d = Math.hypot(z.x - px, z.y - py);
            if (d < 75 + z.r) {
                double da = Math.atan2(z.y - py, z.x - px) - angle;
                while (da > Math.PI) da -= 2 * Math.PI;
                while (da < -Math.PI) da += 2 * Math.PI;
                if (Math.abs(da) < 1.1) hitZombie(z, 45 * m, Math.cos(angle) * 700, Math.sin(angle) * 700);
            }
        }
    }

    void throwGrenade() {
        if (grenades <= 0 || gCd > 0) return;
        grenades--; gCd = 0.5;
        Grenade g = new Grenade();
        g.x = px; g.y = py; g.vx = Math.cos(angle) * 560; g.vy = Math.sin(angle) * 560;
        gs.add(g);
        SoundManager.play(SoundManager.SWING);
    }

    void updateWave(double dt) {
        comboT -= dt; if (comboT <= 0) combo = 0;
        announceT -= dt;
        if (!waveActive) {
            breakT -= dt;
            if (breakT <= 0) startWave();
        } else {
            spawnT -= dt;
            if (toSpawn > 0 && spawnT <= 0 && zs.size() < 45) {
                spawnT = Math.max(0.25, 1.1 - wave * 0.05);
                if (spawn(pickType())) toSpawn--;
            }
            if (toSpawn <= 0 && zs.isEmpty()) {
                waveActive = false; breakT = 14;
                int bonus = 100 + wave * 50;
                score += bonus; cash += bonus;
                php = Math.min(pmax, php + 20);
                announce("WAVE " + wave + " CLEARED!  +" + bonus);
            }
        }
    }

    void hitZombie(Zombie z, double dmg, double vx, double vy) {
        z.hp -= dmg; z.flash = 0.08;
        double l = Math.hypot(vx, vy);
        if (l > 0) {
            double kb = z.t == ZType.BOSS ? 25 : z.t == ZType.TANK ? 70 : 180;
            z.kx += vx / l * kb; z.ky += vy / l * kb;
        }
        burst(z.x, z.y, 3, 140, new Color(150, 10, 10), 0.5, 4);
        SoundManager.play(SoundManager.HIT);
    }

    void updateBullets(double dt) {
        for (Iterator<Bullet> it = bs.iterator(); it.hasNext(); ) {
            Bullet b = it.next();
            b.x += b.vx * dt; b.y += b.vy * dt; b.life -= dt;
            boolean dead = b.life <= 0 || b.x < 0 || b.y < 0 || b.x > WW || b.y > WH;
            if (!dead) for (Rectangle2D.Double o : obs) if (o.contains(b.x, b.y)) { dead = true; burst(b.x, b.y, 4, 140, new Color(220, 220, 160), 0.25, 2); break; }
            if (!dead) {
                if (b.hostile) {
                    if (Math.hypot(b.x - px, b.y - py) < PR + 5 ||
                        (nearestLocalPlayer(b.x,b.y) != null && Math.hypot(b.x-nearestLocalPlayer(b.x,b.y).x,b.y-nearestLocalPlayer(b.x,b.y).y) < PR+5)) {
                        damageNearestPlayer(b.x,b.y,b.dmg); dead = true;
                    }
                } else {
                    for (Zombie z : zs) {
                        if (z == b.last || z.hp <= 0) continue;
                        if (Math.hypot(b.x - z.x, b.y - z.y) < z.r + 3) {
                            hitZombie(z, b.dmg, b.vx, b.vy);
                            b.last = z;
                            if (b.pierce-- <= 0) dead = true;
                            break;
                        }
                    }
                }
            }
            if (dead) it.remove();
        }
    }

    void updateGrenades(double dt) {
        for (Iterator<Grenade> it = gs.iterator(); it.hasNext(); ) {
            Grenade g = it.next();
            double nx = g.x + g.vx * dt, ny = g.y + g.vy * dt;
            if (inObstacle(nx, ny, 0) || nx < 0 || ny < 0 || nx > WW || ny > WH) { g.vx = -g.vx * 0.4; g.vy = -g.vy * 0.4; }
            else { g.x = nx; g.y = ny; }
            double f = Math.pow(0.18, dt);
            g.vx *= f; g.vy *= f;
            g.t -= dt;
            if (g.t <= 0) { explode(g.x, g.y); it.remove(); }
        }
    }

    void explode(double x, double y) {
        double R = 190, m = dmgMult * (dmgT > 0 ? 2 : 1);
        for (Zombie z : zs) {
            double d = Math.hypot(z.x - x, z.y - y);
            if (d < R + z.r) {
                hitZombie(z, 230 * m * (1 - 0.7 * Math.min(1, d / R)), z.x - x, z.y - y);
                z.kx += (z.x - x) / Math.max(1, d) * 400; z.ky += (z.y - y) / Math.max(1, d) * 400;
            }
        }
        double pd = Math.hypot(px - x, py - y);
        if (pd < R) hurtPlayer(35 * (1 - pd / R));
        burst(x, y, 40, 420, new Color(255, 150, 30), 0.7, 7);
        burst(x, y, 25, 260, new Color(90, 90, 90), 1.0, 9);
        shake = 14; SoundManager.play(SoundManager.BOOM);
    }

    void nuke() {
        for (Zombie z : zs) {
            if (z.t == ZType.BOSS) z.hp -= z.maxHp * 0.3; else z.hp = 0;
            z.flash = 0.2;
        }
        nukeFlash = 0.8; shake = 16; SoundManager.play(SoundManager.BOOM);
        announce("NUKE!");
    }

    void hurtPlayer(double d) {
        if (state != State.PLAYING) return;
        if (shieldT > 0) d *= 0.2;
        php -= d; hurtT = 0.3; shake = Math.max(shake, 5); combo = 0;
        burst(px, py, 5, 150, new Color(170, 10, 10), 0.5, 4);
        SoundManager.play(SoundManager.HURT);
        if (php <= 0) {
            php = 0;
            boolean someoneAlive=false;
            for(LocalPlayer lp:localPlayers) if(lp!=null && lp.alive) someoneAlive=true;
            if(!someoneAlive) {
                state = State.OVER;
                if (score > highScore) {
                    highScore = score; newHigh = true;
                    try { Files.writeString(HS, "" + highScore); } catch (Exception e) { /* ignore */ }
                }
            }
        }
    }

    void updateZombies(double dt) {
        List<Zombie> add = new ArrayList<>();
        for (Zombie z : zs) {
            if (z.hp <= 0) continue;
            double tx = nearestPlayerX(z.x, z.y), ty = nearestPlayerY(z.x, z.y);
            double dx = tx - z.x, dy = ty - z.y, d = Math.max(0.001, Math.hypot(dx, dy));
            z.ang = Math.atan2(dy, dx); z.atkT -= dt; z.flash -= dt;
            double mvx = dx / d, mvy = dy / d, sp = z.speed;
            if (z.t == ZType.SPITTER) {
                if (d < 300) { mvx = -mvx; mvy = -mvy; sp *= 0.8; } else if (d < 420) sp = 0;
                z.spitT -= dt;
                if (d < 560 && z.spitT <= 0) {
                    z.spitT = 2.2;
                    double a = Math.atan2(dy, dx);
                    bs.add(new Bullet(z.x, z.y, Math.cos(a) * 330, Math.sin(a) * 330, 12 * DDMG[difficulty], true, 0));
                    SoundManager.play(SoundManager.SPIT);
                }
            }
            if (z.t == ZType.BOSS) {
                z.specT -= dt;
                if (z.charge > 0) { z.charge -= dt; sp *= 3.2; }
                else if (z.specT <= 0 && d < 700) { z.charge = 0.9; z.specT = 5 + rnd.nextDouble() * 2; shake = Math.max(shake, 8); SoundManager.play(SoundManager.GROWL); }
                if (!z.summoned && z.hp < z.maxHp * 0.5) {
                    z.summoned = true;
                    for (int i = 0; i < 4; i++) add.add(mk(ZType.RUNNER, z.x + rnd.nextInt(120) - 60, z.y + rnd.nextInt(120) - 60));
                    announce("THE BOSS CALLS FOR BACKUP!");
                }
            }
            double sx = 0, sy = 0;
            for (Zombie o : zs) {
                if (o == z || o.hp <= 0) continue;
                double ox = z.x - o.x, oy = z.y - o.y, od2 = ox * ox + oy * oy, mn = z.r + o.r;
                if (od2 < mn * mn && od2 > 0.01) { double od = Math.sqrt(od2); sx += ox / od * (mn - od); sy += oy / od * (mn - od); }
            }
            z.x += (mvx * sp + z.kx) * dt + sx * 0.5;
            z.y += (mvy * sp + z.ky) * dt + sy * 0.5;
            double kf = Math.max(0, 1 - 8 * dt);
            z.kx *= kf; z.ky *= kf;
            double[] p = resolve(z.x, z.y, z.r);
            z.x = p[0]; z.y = p[1];
            if (z.dmg > 0 && d < z.r + PR + 6 && z.atkT <= 0) {
                z.atkT = 0.8;
                damageNearestPlayer(z.x, z.y, z.dmg * DDMG[difficulty]);
            }
            if (rnd.nextDouble() < 0.0006) SoundManager.play(SoundManager.GROWL);
        }
        for (Iterator<Zombie> it = zs.iterator(); it.hasNext(); ) {
            Zombie z = it.next();
            if (z.hp <= 0) { onKill(z); it.remove(); }
        }
        zs.addAll(add);
    }

    void onKill(Zombie z) {
        kills++; combo++; comboT = 3;
        int mult = Math.min(5, 1 + combo / 5);
        int pts = z.pts * mult;
        score += pts; cash += z.pts;
        addText(z.x, z.y - z.r, "+" + pts, mult > 1 ? new Color(255, 170, 40) : Color.WHITE);
        burst(z.x, z.y, z.t == ZType.BOSS ? 50 : 12, 200, new Color(130, 10, 10), 0.8, 5);
        decals.add(new float[]{(float) z.x, (float) z.y, (float) (z.r * (1.2 + rnd.nextDouble()))});
        if (decals.size() > 300) decals.remove(0);
        int drops = z.t == ZType.BOSS ? 3 : (rnd.nextDouble() < 0.13 ? 1 : 0);
        for (int i = 0; i < drops; i++) {
            Pickup pk = new Pickup();
            pk.x = z.x + rnd.nextInt(60) - 30; pk.y = z.y + rnd.nextInt(60) - 30;
            double r = rnd.nextDouble() * 100;
            pk.t = r < 25 ? PType.HEALTH : r < 55 ? PType.AMMO : r < 65 ? PType.GRENADE : r < 75 ? PType.SHIELD
                    : r < 85 ? PType.SPEED : r < 95 ? PType.DAMAGE : PType.NUKE;
            if (!inObstacle(pk.x, pk.y, 10)) pks.add(pk);
        }
    }

    void updatePickups(double dt) {
        for (Iterator<Pickup> it = pks.iterator(); it.hasNext(); ) {
            Pickup k = it.next();
            k.life -= dt;
            if (k.life <= 0) { it.remove(); continue; }
            LocalPlayer collector = nearestLocalPlayer(k.x, k.y);
            if (collector != null && Math.hypot(k.x-collector.x,k.y-collector.y) < 28) {
                collector.hp = Math.min(100, collector.hp + (k.t == PType.HEALTH ? 35 : 0));
                if (k.t == PType.HEALTH) { addText(collector.x,collector.y-30,"+HEALTH",new Color(120,255,160)); SoundManager.play(SoundManager.PICK); it.remove(); continue; }
            }
            if (Math.hypot(k.x - px, k.y - py) < 28) {
                String txt = "";
                switch (k.t) {
                    case HEALTH: php = Math.min(pmax, php + 35); txt = "+HEALTH"; break;
                    case AMMO:
                        for (int i = 0; i < 3; i++) if (unlocked[i]) weapons[i].reserve = Math.min(weapons[i].maxRes, weapons[i].reserve + weapons[i].magSize * 2);
                        txt = "+AMMO"; break;
                    case GRENADE: grenades = Math.min(9, grenades + 2); txt = "+2 GRENADES"; break;
                    case SHIELD: shieldT = 10; txt = "SHIELD"; break;
                    case SPEED: speedT = 10; txt = "SPEED BOOST"; break;
                    case DAMAGE: dmgT = 10; txt = "DOUBLE DAMAGE"; break;
                    default: nuke(); txt = "NUKE"; break;
                }
                addText(px, py - 30, txt, new Color(120, 255, 160));
                SoundManager.play(SoundManager.PICK);
                it.remove();
            }
        }
    }

    void burst(double x, double y, int n, double spd, Color c, double life, double size) {
        for (int i = 0; i < n && ps.size() < 900; i++) {
            Particle p = new Particle();
            double a = rnd.nextDouble() * Math.PI * 2, s = spd * (0.3 + rnd.nextDouble());
            p.x = x; p.y = y; p.vx = Math.cos(a) * s; p.vy = Math.sin(a) * s;
            p.life = p.max = life * (0.5 + rnd.nextDouble() * 0.7);
            p.size = size * (0.6 + rnd.nextDouble() * 0.8); p.c = c;
            ps.add(p);
        }
    }

    void addText(double x, double y, String s, Color c) {
        FloatingText f = new FloatingText(); f.x = x; f.y = y; f.s = s; f.c = c; fts.add(f);
    }

    void updateFx(double dt) {
        for (Iterator<Particle> it = ps.iterator(); it.hasNext(); ) {
            Particle p = it.next();
            p.x += p.vx * dt; p.y += p.vy * dt;
            double f = Math.pow(0.03, dt);
            p.vx *= f; p.vy *= f; p.life -= dt;
            if (p.life <= 0) it.remove();
        }
        for (Iterator<FloatingText> it = fts.iterator(); it.hasNext(); ) {
            FloatingText f = it.next();
            f.y -= 40 * dt; f.life -= dt;
            if (f.life <= 0) it.remove();
        }
        shake = Math.max(0, shake - 35 * dt);
        hurtT -= dt; nukeFlash -= dt;
    }

    // ------------------------------------------------------------ input
    void buy(int k) {
        if (waveActive) return;
        if (k == KeyEvent.VK_7 && cash >= 200) {
            cash -= 200;
            for (int i = 0; i < 3; i++) if (unlocked[i]) weapons[i].reserve = Math.min(weapons[i].maxRes, weapons[i].reserve + weapons[i].magSize * 3);
            SoundManager.play(SoundManager.PICK);
        } else if (k == KeyEvent.VK_8 && cash >= 250 && php < pmax) {
            cash -= 250; php = pmax; SoundManager.play(SoundManager.PICK);
        } else if (k == KeyEvent.VK_9 && cash >= 400 + dmgLevel * 200) {
            cash -= 400 + dmgLevel * 200; dmgLevel++; dmgMult += 0.15; SoundManager.play(SoundManager.PICK);
        } else if (k == KeyEvent.VK_0 && cash >= 180 && grenades < 9) {
            cash -= 180; grenades = Math.min(9, grenades + 3); SoundManager.play(SoundManager.PICK);
        }
    }

    @Override public void keyPressed(KeyEvent e) {
        int k = e.getKeyCode();
        if (k < keys.length) keys[k] = true;
        if (state == State.PLAYING && k == KeyEvent.VK_F) { mouseDown = true; clickShot = true; }
        if (k == KeyEvent.VK_M) SoundManager.mute = !SoundManager.mute;
        switch (state) {
            case MENU:
                if (k == KeyEvent.VK_1) difficulty = 0;
                if (k == KeyEvent.VK_2) difficulty = 1;
                if (k == KeyEvent.VK_3) difficulty = 2;
                if (k == KeyEvent.VK_LEFT || k == KeyEvent.VK_A) difficulty = Math.max(0, difficulty - 1);
                if (k == KeyEvent.VK_RIGHT || k == KeyEvent.VK_D) difficulty = Math.min(2, difficulty + 1);
                if (k == KeyEvent.VK_ENTER || k == KeyEvent.VK_SPACE) newGame();
                break;
            case PLAYING:
                if (k >= KeyEvent.VK_1 && k <= KeyEvent.VK_3) {
                    int i = k - KeyEvent.VK_1;
                    if (unlocked[i] && i != curW) { curW = i; reloadT = 0; fireT = 0.15; }
                }
                if (k == KeyEvent.VK_R) startReload();
                if (k == KeyEvent.VK_V || k == KeyEvent.VK_SPACE) melee();
                if (k == KeyEvent.VK_G) throwGrenade();
                if (k == KeyEvent.VK_ENTER && !waveActive && breakT > 1) breakT = 0.5;
                if (k == KeyEvent.VK_ESCAPE || k == KeyEvent.VK_P) state = State.PAUSED;
                buy(k);
                break;
            case PAUSED:
                if (k == KeyEvent.VK_ESCAPE || k == KeyEvent.VK_P || k == KeyEvent.VK_ENTER) { state = State.PLAYING; last = System.nanoTime(); }
                if (k == KeyEvent.VK_Q) state = State.MENU;
                break;
            default:
                if (k == KeyEvent.VK_ENTER || k == KeyEvent.VK_SPACE) state = State.MENU;
        }
    }
    @Override public void keyReleased(KeyEvent e) {
        int k=e.getKeyCode();
        if (k < keys.length) keys[k] = false;
        if (k == KeyEvent.VK_F) { mouseDown=false; clickShot=false; }
    }
    @Override public void keyTyped(KeyEvent e) { }
    @Override public void mousePressed(MouseEvent e) {
        requestFocusInWindow();
        if (e.getButton() == MouseEvent.BUTTON1) {
            if (state == State.MENU) { newGame(); return; }
            if (state == State.OVER) { state = State.MENU; return; }
            mouseDown = true; clickShot = true;
        } else if (e.getButton() == MouseEvent.BUTTON3 && state == State.PLAYING) throwGrenade();
    }
    @Override public void mouseReleased(MouseEvent e) { if (e.getButton() == MouseEvent.BUTTON1) { mouseDown = false; clickShot = false; } }
    @Override public void mouseMoved(MouseEvent e) { mx = e.getX(); my = e.getY(); }
    @Override public void mouseDragged(MouseEvent e) { mx = e.getX(); my = e.getY(); }
    @Override public void mouseClicked(MouseEvent e) { }
    @Override public void mouseEntered(MouseEvent e) { }
    @Override public void mouseExited(MouseEvent e) { }

    // ------------------------------------------------------------ rendering
    void str(Graphics2D g, String s, int x, int y, Color c) {
        g.setColor(new Color(0, 0, 0, 170)); g.drawString(s, x + 2, y + 2);
        g.setColor(c); g.drawString(s, x, y);
    }
    void cstr(Graphics2D g, String s, int cx, int y, Color c) {
        str(g, s, cx - g.getFontMetrics().stringWidth(s) / 2, y, c);
    }
    void bar(Graphics2D g, int x, int y, int w, int h, double f, Color c) {
        g.setColor(new Color(0, 0, 0, 160)); g.fillRoundRect(x - 2, y - 2, w + 4, h + 4, 6, 6);
        g.setColor(c); g.fillRoundRect(x, y, (int) (w * Math.max(0, Math.min(1, f))), h, 4, 4);
    }

    @Override protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.BLACK); g.fillRect(0, 0, W, H);
        if (state == State.MENU) { drawMenu(g); drawCross(g); return; }
        AffineTransform base = g.getTransform();
        double sx = (rnd.nextDouble() - 0.5) * shake, sy = (rnd.nextDouble() - 0.5) * shake;
        g.translate(-camX + sx, -camY + sy);
        drawWorld(g);
        g.setTransform(base);
        float rad = 560 + (flash > 0 ? 70 : 0);
        g.setPaint(new RadialGradientPaint(new Point2D.Float((float) (px - camX), (float) (py - camY)), rad,
                new float[]{0f, 0.45f, 1f},
                new Color[]{new Color(0, 0, 0, 0), new Color(0, 0, 0, 70), new Color(0, 0, 0, 215)}));
        g.fillRect(0, 0, W, H);
        if (hurtT > 0) { g.setColor(new Color(200, 0, 0, (int) Math.min(110, hurtT / 0.3 * 110))); g.fillRect(0, 0, W, H); }
        if (php < pmax * 0.3 && state == State.PLAYING) {
            g.setColor(new Color(160, 0, 0, (int) (30 + 30 * Math.sin(gameT * 8)))); g.fillRect(0, 0, W, H);
        }
        if (nukeFlash > 0) { g.setColor(new Color(255, 255, 255, (int) Math.min(255, nukeFlash / 0.8 * 255))); g.fillRect(0, 0, W, H); }
        drawHUD(g);
        drawMinimap(g);
        if (state == State.PAUSED) {
            g.setColor(new Color(0, 0, 0, 160)); g.fillRect(0, 0, W, H);
            g.setFont(F80); cstr(g, "PAUSED", W / 2, 290, Color.WHITE);
            g.setFont(F20); cstr(g, "ESC / P / ENTER = resume      Q = main menu", W / 2, 340, Color.LIGHT_GRAY);
        }
        if (state == State.OVER) {
            g.setColor(new Color(60, 0, 0, 190)); g.fillRect(0, 0, W, H);
            g.setFont(F80); cstr(g, "YOU DIED", W / 2, 250, new Color(220, 30, 30));
            g.setFont(F34);
            cstr(g, "Score: " + score, W / 2, 330, Color.WHITE);
            g.setFont(F20);
            cstr(g, "Wave reached: " + wave + "     Zombies killed: " + kills, W / 2, 370, Color.LIGHT_GRAY);
            cstr(g, newHigh ? "NEW HIGH SCORE!" : "High score: " + highScore, W / 2, 410, newHigh ? Color.YELLOW : Color.LIGHT_GRAY);
            cstr(g, "Press ENTER or click to return to menu", W / 2, 470, Color.WHITE);
        }
        drawCross(g);
    }

    void drawWorld(Graphics2D g) {
        int x0 = (int) Math.floor(camX / 100) - 1, y0 = (int) Math.floor(camY / 100) - 1;
        for (int tx = x0; tx <= x0 + 13; tx++)
            for (int ty = y0; ty <= y0 + 9; ty++) {
                if (tx < 0 || ty < 0 || tx >= WW / 100 || ty >= WH / 100) continue;
                int h = (tx * 73856093 ^ ty * 19349663) & 0x7fffffff;
                g.setColor(new Color(40 + h % 12, 46 + h % 10, 36 + h % 8));
                g.fillRect(tx * 100, ty * 100, 100, 100);
                if (h % 4 == 0) {
                    g.setColor(new Color(60, 85, 50));
                    int gx = tx * 100 + h % 80 + 10, gy = ty * 100 + (h / 7) % 80 + 10;
                    g.drawLine(gx, gy, gx - 3, gy - 8); g.drawLine(gx, gy, gx + 1, gy - 10); g.drawLine(gx, gy, gx + 4, gy - 7);
                }
            }
        g.setColor(new Color(0, 0, 0, 35));
        for (int tx = x0; tx <= x0 + 13; tx++) g.drawLine(tx * 100, 0, tx * 100, WH);
        for (int ty = y0; ty <= y0 + 9; ty++) g.drawLine(0, ty * 100, WW, ty * 100);
        for (float[] d : decals) {
            if (d[0] < camX - 80 || d[0] > camX + W + 80 || d[1] < camY - 80 || d[1] > camY + H + 80) continue;
            g.setColor(new Color(90, 8, 8, 150));
            g.fill(new Ellipse2D.Double(d[0] - d[2], d[1] - d[2] * 0.7, d[2] * 2, d[2] * 1.4));
        }
        g.setColor(new Color(110, 30, 20)); g.setStroke(new BasicStroke(10)); g.drawRect(-5, -5, WW + 10, WH + 10);
        g.setStroke(new BasicStroke(1));
        int oi = 0;
        for (Rectangle2D.Double o : obs) {
            g.setColor(new Color(0, 0, 0, 80)); g.fillRect((int) o.x + 7, (int) o.y + 7, (int) o.width, (int) o.height);
            boolean crate = (oi++ % 2) == 0;
            g.setColor(crate ? new Color(110, 80, 50) : new Color(85, 88, 92));
            g.fill(o);
            g.setColor(crate ? new Color(140, 105, 70) : new Color(110, 114, 118));
            g.fillRect((int) o.x, (int) o.y, (int) o.width, 7);
            g.setColor(crate ? new Color(60, 42, 25) : new Color(50, 52, 56));
            g.setStroke(new BasicStroke(3)); g.draw(o);
            if (crate) { g.setStroke(new BasicStroke(2)); g.drawLine((int) o.x, (int) o.y, (int) (o.x + o.width), (int) (o.y + o.height)); g.drawLine((int) (o.x + o.width), (int) o.y, (int) o.x, (int) (o.y + o.height)); }
            g.setStroke(new BasicStroke(1));
        }
        for (Pickup k : pks) drawPickup(g, k);
        for (Grenade gr : gs) {
            g.setColor(new Color(0, 0, 0, 80)); g.fillOval((int) gr.x - 7, (int) gr.y - 3, 14, 8);
            g.setColor(gr.t < 0.5 && ((int) (gr.t * 16)) % 2 == 0 ? Color.RED : new Color(60, 90, 50));
            g.fillOval((int) gr.x - 7, (int) gr.y - 7, 14, 14);
        }
        for (Zombie z : zs) drawZombie(g, z);
        drawPlayer(g);
        for (int i=0;i<localPlayers.length;i++) drawLocalPlayer(g,localPlayers[i],i+2);
        for (Bullet b : bs) {
            double l = Math.hypot(b.vx, b.vy);
            g.setStroke(new BasicStroke(b.hostile ? 4 : 2));
            g.setColor(b.hostile ? new Color(120, 255, 60) : new Color(255, 235, 130));
            g.drawLine((int) b.x, (int) b.y, (int) (b.x - b.vx / l * (b.hostile ? 10 : 22)), (int) (b.y - b.vy / l * (b.hostile ? 10 : 22)));
        }
        g.setStroke(new BasicStroke(1));
        for (Particle p : ps) {
            int a = (int) (255 * Math.max(0, Math.min(1, p.life / p.max)));
            g.setColor(new Color(p.c.getRed(), p.c.getGreen(), p.c.getBlue(), a));
            g.fillOval((int) (p.x - p.size / 2), (int) (p.y - p.size / 2), (int) Math.max(1, p.size), (int) Math.max(1, p.size));
        }
        g.setFont(F16);
        for (FloatingText f : fts) {
            int a = (int) (255 * Math.min(1, f.life / 0.5));
            g.setColor(new Color(0, 0, 0, a / 2)); g.drawString(f.s, (int) f.x - 19, (int) f.y + 1);
            g.setColor(new Color(f.c.getRed(), f.c.getGreen(), f.c.getBlue(), a)); g.drawString(f.s, (int) f.x - 20, (int) f.y);
        }
    }

    void drawZombie(Graphics2D g, Zombie z) {
        AffineTransform old = g.getTransform();
        int r = (int) z.r;
        g.setColor(new Color(0, 0, 0, 70)); g.fillOval((int) z.x - r, (int) z.y - r / 2, r * 2, r);
        g.translate(z.x, z.y); g.rotate(z.ang);
        Color c;
        switch (z.t) {
            case WALKER: c = new Color(90, 140, 80); break;
            case RUNNER: c = new Color(150, 170, 70); break;
            case TANK: c = new Color(70, 100, 100); break;
            case SPITTER: c = new Color(120, 190, 50); break;
            default: c = z.charge > 0 ? new Color(220, 60, 40) : new Color(150, 40, 50); break;
        }
        if (z.flash > 0) c = Color.WHITE;
        g.setColor(c.darker()); g.fillRoundRect(r - 4, -r + 2, r, 7, 5, 5); g.fillRoundRect(r - 4, r - 9, r, 7, 5, 5);
        g.setColor(c); g.fillOval(-r, -r, r * 2, r * 2);
        g.setColor(c.darker().darker()); g.setStroke(new BasicStroke(2)); g.drawOval(-r, -r, r * 2, r * 2);
        if (z.t == ZType.TANK || z.t == ZType.BOSS) { g.setColor(c.darker()); g.fillOval(-r / 2, -r / 2, r, r); }
        g.setColor(z.t == ZType.BOSS ? Color.YELLOW : Color.RED);
        g.fillOval(r / 3, -r / 2, 5, 5); g.fillOval(r / 3, r / 2 - 5, 5, 5);
        g.setStroke(new BasicStroke(1));
        g.setTransform(old);
        if (z.hp < z.maxHp && z.t != ZType.BOSS) {
            g.setColor(new Color(0, 0, 0, 160)); g.fillRect((int) z.x - r, (int) z.y - r - 12, r * 2, 5);
            g.setColor(new Color(200, 40, 40)); g.fillRect((int) z.x - r, (int) z.y - r - 12, (int) (r * 2 * Math.max(0, z.hp / z.maxHp)), 5);
        }
    }

    void drawPlayer(Graphics2D g) {
        Weapon w = weapons[curW];
        if (flash > 0) {
            Polygon cone = new Polygon();
            cone.addPoint((int) px, (int) py);
            cone.addPoint((int) (px + Math.cos(angle - 0.35) * 600), (int) (py + Math.sin(angle - 0.35) * 600));
            cone.addPoint((int) (px + Math.cos(angle + 0.35) * 600), (int) (py + Math.sin(angle + 0.35) * 600));
            g.setColor(new Color(255, 240, 160, 22)); g.fillPolygon(cone);
        } else {
            Polygon cone = new Polygon();
            cone.addPoint((int) px, (int) py);
            cone.addPoint((int) (px + Math.cos(angle - 0.3) * 520), (int) (py + Math.sin(angle - 0.3) * 520));
            cone.addPoint((int) (px + Math.cos(angle + 0.3) * 520), (int) (py + Math.sin(angle + 0.3) * 520));
            g.setColor(new Color(255, 245, 200, 14)); g.fillPolygon(cone);
        }
        g.setColor(new Color(0, 0, 0, 80)); g.fillOval((int) px - 16, (int) py - 6, 32, 20);
        AffineTransform old = g.getTransform();
        g.translate(px, py); g.rotate(angle);
        int gl = curW == 0 ? 20 : curW == 1 ? 28 : 32;
        g.setColor(new Color(35, 35, 40)); g.fillRoundRect(8, -4, gl, 8, 3, 3);
        g.setColor(new Color(60, 60, 70)); g.fillRect(8 + gl - 6, -2, 6, 4);
        g.setColor(new Color(230, 190, 150)); g.fillOval(14, -9, 8, 8); g.fillOval(22, 1, 8, 8);
        g.setColor(speedT > 0 ? new Color(90, 200, 255) : new Color(60, 115, 180)); g.fillOval(-16, -16, 32, 32);
        g.setColor(new Color(30, 60, 100)); g.setStroke(new BasicStroke(2)); g.drawOval(-16, -16, 32, 32);
        g.setColor(new Color(45, 50, 60)); g.fillOval(-9, -9, 18, 18);
        if (swingT > 0) { g.setColor(new Color(255, 255, 255, 170)); g.setStroke(new BasicStroke(4)); g.drawArc(-60, -60, 120, 120, -60, 120); }
        if (flash > 0) {
            g.setColor(new Color(255, 220, 90));
            int[] fx = {8 + gl, 8 + gl + 18, 8 + gl, 8 + gl + 8}, fy = {-6, 0, 6, 0};
            g.fillPolygon(fx, fy, 4);
        }
        g.setStroke(new BasicStroke(1));
        g.setTransform(old);
        g.setFont(F12); cstr(g, playerNames[0] + " (P1)", (int)px, (int)py - 24, Color.WHITE);
        if (shieldT > 0) {
            g.setColor(new Color(80, 220, 255, 90 + (int) (50 * Math.sin(gameT * 10))));
            g.setStroke(new BasicStroke(3)); g.drawOval((int) px - 26, (int) py - 26, 52, 52); g.setStroke(new BasicStroke(1));
        }
    }

    void drawLocalPlayer(Graphics2D g, LocalPlayer p, int number) {
        if (p == null) return;
        int x=(int)p.x, y=(int)p.y;
        g.setColor(new Color(0,0,0,90)); g.fillOval(x-17,y-7,34,22);
        AffineTransform old=g.getTransform(); g.translate(p.x,p.y); g.rotate(p.angle);
        g.setColor(new Color(35,35,40)); g.fillRoundRect(8,-4,27,8,3,3);
        g.setColor(p.color); g.fillOval(-15,-15,30,30);
        g.setColor(p.color.darker()); g.setStroke(new BasicStroke(2)); g.drawOval(-15,-15,30,30);
        g.setTransform(old); g.setStroke(new BasicStroke(1));
        g.setFont(F12); cstr(g,p.name+" (P"+number+")",(int)p.x,(int)p.y-23,p.alive?Color.WHITE:Color.RED);
        bar(g,x-18,y+18,36,5,p.hp/100.0,new Color(70,210,100));
        if (!p.alive) { g.setColor(Color.RED); g.drawLine(x-12,y-12,x+12,y+12); g.drawLine(x+12,y-12,x-12,y+12); }
    }

    void drawPickup(Graphics2D g, Pickup k) {
        if (k.life < 3 && ((int) (k.life * 6)) % 2 == 0) return;
        double bob = Math.sin(gameT * 5 + k.x) * 3;
        Color c; String l;
        switch (k.t) {
            case HEALTH: c = new Color(230, 60, 80); l = "+"; break;
            case AMMO: c = new Color(240, 200, 60); l = "A"; break;
            case SHIELD: c = new Color(80, 200, 255); l = "S"; break;
            case SPEED: c = new Color(90, 230, 120); l = ">"; break;
            case DAMAGE: c = new Color(255, 130, 40); l = "D"; break;
            case NUKE: c = new Color(230, 230, 230); l = "N"; break;
            default: c = new Color(110, 150, 90); l = "G"; break;
        }
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 60)); g.fillOval((int) k.x - 20, (int) (k.y + bob) - 20, 40, 40);
        g.setColor(c); g.fillOval((int) k.x - 12, (int) (k.y + bob) - 12, 24, 24);
        g.setColor(Color.BLACK); g.setFont(F16);
        g.drawString(l, (int) k.x - g.getFontMetrics().stringWidth(l) / 2, (int) (k.y + bob) + 6);
    }

    void drawHUD(Graphics2D g) {
        g.setFont(F20);
        str(g, playerNames[0]+" (P1)   SCORE  " + score, 20, 30, Color.WHITE);
        for (int i=0;i<localPlayers.length;i++) {
            LocalPlayer lp=localPlayers[i];
            if(lp!=null) str(g, "P"+(i+2)+" "+lp.name+"  HP "+(int)lp.hp, W-250, 210+i*20, lp.alive?playerColors[i+1]:Color.RED);
        }
        str(g, "$ " + cash, 20, 54, new Color(255, 220, 90));
        g.setFont(F16);
        str(g, "KILLS " + kills + "   ZOMBIES LEFT " + (toSpawn + zs.size()), 20, 76, Color.LIGHT_GRAY);
        if (combo >= 5) { g.setFont(F20); str(g, "COMBO x" + Math.min(5, 1 + combo / 5), 20, 102, new Color(255, 170, 40)); }
        bar(g, 20, H - 46, 260, 18, php / pmax, php > pmax * 0.3 ? new Color(210, 50, 60) : new Color(255, 90, 40));
        g.setFont(F12); str(g, "HP " + (int) php + "/" + (int) pmax, 26, H - 32, Color.WHITE);
        bar(g, 20, H - 22, 260, 8, stamina / 100, exhausted ? new Color(200, 120, 40) : new Color(70, 190, 230));
        int by = H - 80; g.setFont(F12);
        if (shieldT > 0) { str(g, "SHIELD " + (int) Math.ceil(shieldT) + "s", 20, by, new Color(80, 220, 255)); by -= 16; }
        if (speedT > 0) { str(g, "SPEED " + (int) Math.ceil(speedT) + "s", 20, by, new Color(90, 230, 120)); by -= 16; }
        if (dmgT > 0) { str(g, "2x DAMAGE " + (int) Math.ceil(dmgT) + "s", 20, by, new Color(255, 130, 40)); }
        Weapon w = weapons[curW];
        g.setFont(F34);
        String ammo = w.mag + " / " + w.reserve;
        str(g, ammo, W - 30 - g.getFontMetrics().stringWidth(ammo), H - 50, w.mag == 0 ? Color.RED : Color.WHITE);
        g.setFont(F16);
        str(g, w.name + "   GRENADES: " + grenades, W - 30 - g.getFontMetrics().stringWidth(w.name + "   GRENADES: " + grenades), H - 82, Color.LIGHT_GRAY);
        for (int i = 0; i < 3; i++) {
            int x = W - 30 - 3 * 78 + i * 78, y = H - 36;
            g.setColor(i == curW ? new Color(255, 255, 255, 60) : new Color(0, 0, 0, 100)); g.fillRoundRect(x, y, 72, 22, 6, 6);
            g.setFont(F12); str(g, unlocked[i] ? (i + 1) + " " + weapons[i].name : (i + 1) + " LOCKED", x + 6, y + 15, unlocked[i] ? Color.WHITE : Color.GRAY);
        }
        if (reloadT > 0) {
            bar(g, mx - 30, my + 26, 60, 6, 1 - reloadT / w.reload, Color.WHITE);
            g.setFont(F12); cstr(g, "RELOADING", mx, my + 48, Color.WHITE);
        }
        if (announceT > 0) {
            g.setFont(F34);
            int a = (int) (255 * Math.min(1, announceT));
            g.setColor(new Color(0, 0, 0, a / 2)); g.drawString(announce, W / 2 - g.getFontMetrics().stringWidth(announce) / 2 + 2, 172);
            g.setColor(new Color(255, 80, 60, a)); g.drawString(announce, W / 2 - g.getFontMetrics().stringWidth(announce) / 2, 170);
        }
        for (Zombie z : zs) if (z.t == ZType.BOSS) {
            bar(g, W / 2 - 250, 20, 500, 16, z.hp / z.maxHp, new Color(190, 30, 50));
            g.setFont(F12); cstr(g, "BOSS", W / 2, 33, Color.WHITE);
        }
        if (!waveActive && state != State.OVER) {
            g.setFont(F20);
            cstr(g, "WAVE " + (wave + 1) + " IN " + (int) Math.ceil(Math.max(0, breakT)) + "s   (ENTER = skip)", W / 2, 215, Color.WHITE);
            int x = 20, y = H / 2 - 60;
            g.setColor(new Color(0, 0, 0, 150)); g.fillRoundRect(x, y, 300, 130, 10, 10);
            g.setFont(F16);
            str(g, "SHOP", x + 12, y + 24, new Color(255, 220, 90));
            String[] n = {"[7] Ammo pack  $200", "[8] Full heal  $250", "[9] Damage +15%  $" + (400 + dmgLevel * 200), "[0] Grenades +3  $180"};
            int[] cost = {200, 250, 400 + dmgLevel * 200, 180};
            for (int i = 0; i < 4; i++) str(g, n[i], x + 12, y + 50 + i * 22, cash >= cost[i] ? Color.WHITE : Color.GRAY);
        }
        g.setFont(F12);
        str(g, SoundManager.mute ? "[M] sound OFF" : "[M] sound ON", W - 100, H - 8, Color.GRAY);
    }

    void drawMinimap(Graphics2D g) {
        int mw = 180, mh = (int) (180.0 * WH / WW), x = W - mw - 15, y = 15;
        double s = mw / (double) WW;
        g.setColor(new Color(0, 0, 0, 150)); g.fillRect(x, y, mw, mh);
        g.setColor(new Color(120, 120, 120, 150));
        for (Rectangle2D.Double o : obs) g.fillRect(x + (int) (o.x * s), y + (int) (o.y * s), Math.max(2, (int) (o.width * s)), Math.max(2, (int) (o.height * s)));
        for (Pickup k : pks) { g.setColor(Color.YELLOW); g.fillRect(x + (int) (k.x * s) - 1, y + (int) (k.y * s) - 1, 3, 3); }
        for (Zombie z : zs) { g.setColor(z.t == ZType.BOSS ? Color.MAGENTA : Color.RED); int d = z.t == ZType.BOSS ? 6 : 3; g.fillRect(x + (int) (z.x * s) - d / 2, y + (int) (z.y * s) - d / 2, d, d); }
        g.setColor(Color.GREEN); g.fillOval(x + (int) (px * s) - 3, y + (int) (py * s) - 3, 6, 6);
        g.setColor(new Color(255, 255, 255, 120)); g.drawRect(x + (int) (camX * s), y + (int) (camY * s), (int) (W * s), (int) (H * s));
        g.setColor(Color.GRAY); g.drawRect(x, y, mw, mh);
    }

    void drawCross(Graphics2D g) {
        double sp = state == State.PLAYING ? weapons[curW].spread : 0.05;
        int r = (int) (8 + sp * 70);
        g.setColor(new Color(255, 255, 255, 220)); g.setStroke(new BasicStroke(2));
        g.drawOval(mx - r, my - r, r * 2, r * 2);
        g.drawLine(mx - r - 6, my, mx - r + 3, my); g.drawLine(mx + r - 3, my, mx + r + 6, my);
        g.drawLine(mx, my - r - 6, mx, my - r + 3); g.drawLine(mx, my + r - 3, mx, my + r + 6);
        g.fillOval(mx - 1, my - 1, 3, 3);
        g.setStroke(new BasicStroke(1));
    }

    void drawMenu(Graphics2D g) {
        double t = System.nanoTime() / 1e9;
        g.setPaint(new GradientPaint(0, 0, new Color(25, 8, 8), 0, H, new Color(5, 12, 5)));
        g.fillRect(0, 0, W, H);
        for (int i = 0; i < 9; i++) {
            double zx = (i * 137 + t * (20 + i * 4)) % (W + 100) - 50, zy = 520 + 60 * Math.sin(t + i) + (i % 3) * 20;
            g.setColor(new Color(60, 100, 55, 120)); g.fillOval((int) zx - 18, (int) zy - 18, 36, 36);
            g.setColor(new Color(200, 30, 30, 160)); g.fillOval((int) zx + 4, (int) zy - 9, 5, 5); g.fillOval((int) zx + 4, (int) zy + 5, 5, 5);
        }
        g.setFont(F80);
        cstr(g, "ZOMBIE SIEGE", W / 2, 150, new Color(215, 30, 30));
        g.setFont(F20);
        cstr(g, "Survive the endless horde  •  LOCAL 4 PLAYER CO-OP", W / 2, 190, Color.LIGHT_GRAY);
        g.setFont(F34);
        cstr(g, "<  " + DNAME[difficulty] + "  >", W / 2, 260, Color.WHITE);
        g.setFont(F16);
        cstr(g, "1 / 2 / 3 or LEFT / RIGHT to change difficulty", W / 2, 285, Color.GRAY);
        g.setFont(F20);
        if (((int) (t * 2)) % 2 == 0) cstr(g, "PRESS ENTER OR CLICK TO START", W / 2, 340, new Color(255, 220, 90));
        g.setFont(F16);
        String[] help = {"P1: WASD move / F shoot / SHIFT sprint / R reload / 1-3 weapons",
                "P2: Arrow keys move / RIGHT CTRL shoot",
                "P3: IJKL move / U shoot",
                "P4: NUMPAD 8456 move / NUMPAD 0 shoot  |  Shared screen, one keyboard!"};
        for (int i = 0; i < help.length; i++) cstr(g, help[i], W / 2, 400 + i * 26, Color.LIGHT_GRAY);
        g.setFont(F20);
        cstr(g, "HIGH SCORE: " + highScore, W / 2, 560, new Color(255, 220, 90));
    }

    // ------------------------------------------------------------ main

}
