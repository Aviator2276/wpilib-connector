package org.chargingcourses.ccmsim;

import static org.chargingcourses.ccmsim.Session.*;
import java.util.*;

/** Center/Red, meters. Simplified welded field, symmetric about midfield. */
final class Field {
  static final double X = 651.22 * .0254 / 2, Y = 317.677 * .0254 / 2;
  static final double HUB = 3.645, RIM = 1.829, THROAT = 1.435, OPEN = .53;
  static final double R = .075, LENGTH = .41, WIDTH = .36; // radius and bumper half-extents
  private static final double G = 9.81;
  static final int CAPACITY = 6, MAX_FUEL = 600;
  private record Box(double x, double y, double halfX, double halfY, double bottom, double top) {}
  private static final List<Box> SOLIDS = obstacles();

  private static List<Box> obstacles() {
    var boxes = new ArrayList<Box>();
    for (int sign : new int[]{-1, 1}) {
      boxes.add(new Box(sign * HUB, 0, .597, .597, 0, THROAT));
      boxes.add(new Box(sign * (X - .57), sign * .073, .57, .625, 0, 1.99));
      for (int side : new int[]{-1, 1}) {
        boxes.add(new Box(sign * HUB, side * 2.60, .56, .15, 0, 1.02));
        boxes.add(new Box(sign * HUB, side * 3.39, .04, .65, .565, 1.02));
      }
    }
    return List.copyOf(boxes);
  }

  static double ground(double x, double y) {
    if (Math.abs(y) < .597 || Math.abs(y) > 2.45) return 0;
    return .165 * Math.max(0, 1 - Math.abs(Math.abs(x) - HUB) / .564);
  }

  static Terrain terrain(Drive.State d) {
    double dx = .22 * Math.cos(d.yaw()), dy = .22 * Math.sin(d.yaw());
    double front = ground(d.x() + dx, d.y() + dy), back = ground(d.x() - dx, d.y() - dy);
    return new Terrain(Math.max(ground(d.x(), d.y()), (front + back) / 2),
                       Math.atan2(back - front, .44));
  }

  // Separating axes for the rotated bumper rectangle and each solid. The low
  // KitBot clears the overhead trench bars. Fuel still collides with them.
  static boolean clear(double x, double y, double yaw) {
    double c = Math.cos(yaw), s = Math.sin(yaw), ca = Math.abs(c), sa = Math.abs(s);
    double hx = LENGTH * ca + WIDTH * sa, hy = WIDTH * ca + LENGTH * sa;
    if (Math.abs(x) + hx > X || Math.abs(y) + hy > Y) return false;
    for (Box box : SOLIDS) {
      double dx = x - box.x, dy = y - box.y;
      if (box.bottom > 0 || Math.abs(dx) >= hx + box.halfX || Math.abs(dy) >= hy + box.halfY) continue;
      if (Math.abs(dx * c + dy * s) < LENGTH + box.halfX * ca + box.halfY * sa &&
          Math.abs(dy * c - dx * s) < WIDTH + box.halfX * sa + box.halfY * ca) return false;
    }
    return true;
  }

  static Drive.State drive(Drive.Config config, Drive.State from, double l, double r, double dt) {
    var to = Drive.advance(config, from, l, r, dt);
    if (clear(to.x(), to.y(), to.yaw())) return to;
    // Retain free rotation and tangential travel when the normal is blocked.
    double x = from.x(), y = from.y();
    double yaw = clear(x, y, to.yaw()) ? to.yaw() : from.yaw();
    if (clear(to.x(), y, yaw)) x = to.x();
    if (clear(x, to.y(), yaw)) y = to.y();
    double forward = (x - from.x()) * Math.cos(yaw) + (y - from.y()) * Math.sin(yaw);
    double turn = (yaw - from.yaw()) * config.trackMeters() / 2;
    return new Drive.State(x, y, yaw, from.leftMeters() + forward - turn,
        from.rightMeters() + forward + turn, (forward - turn) / dt, (forward + turn) / dt);
  }

  private static final class Ball {
    double x, y, z, vx, vy, vz, returnTime;
    double pickup, startX, startY, startZ;
    Ball next;
    Phase phase = Phase.LOOSE;
    Ball(double x, double y) {
      this.x = x;
      this.y = y;
      z = R + ground(x, y);
    }

    Piece snapshot() { return new Piece(phase, x, y, z, vx, vy, vz); }

    // Resolve contact in the moving surface's frame. Only closing velocities bounce.
    void hit(double nx, double ny, double nz, double penetration, double restitution,
             double surfaceX, double surfaceY) {
      x += nx * penetration;
      y += ny * penetration;
      z += nz * penetration;
      double approach = (vx - surfaceX) * nx + (vy - surfaceY) * ny + vz * nz;
      if (approach >= 0) return;
      double impulse = -approach * (1 + restitution);
      vx += nx * impulse;
      vy += ny * impulse;
      vz += nz * impulse;
    }

    void walls() {
      if (Math.abs(x) > X - R) hit(-Math.signum(x), 0, 0, Math.abs(x) - X + R, .57, 0, 0);
      if (Math.abs(y) > Y - R) hit(0, -Math.signum(y), 0, Math.abs(y) - Y + R, .57, 0, 0);
    }

    void box(Box box, double yaw, double speed, double omega) {
      double dx = x - box.x, dy = y - box.y;
      if (z > box.top + R || z < box.bottom - R ||
          Math.abs(dx) > box.halfX + box.halfY + R || Math.abs(dy) > box.halfX + box.halfY + R) return;
      double c = Math.cos(yaw), s = Math.sin(yaw);
      double u = dx * c + dy * s, v = dy * c - dx * s;
      double a = u - Math.clamp(u, -box.halfX, box.halfX);
      double b = v - Math.clamp(v, -box.halfY, box.halfY);
      double h = z - Math.clamp(z, box.bottom, box.top);
      double dist = Math.sqrt(a * a + b * b + h * h);
      if (dist >= R) return;
      if (dist < 1e-9) {
        if (box.halfX - Math.abs(u) < box.halfY - Math.abs(v)) a = Math.copySign(1, u);
        else b = Math.copySign(1, v);
        hit(a*c-b*s, a*s+b*c, 0, R + Math.min(box.halfX-Math.abs(u), box.halfY-Math.abs(v)),
            .35, speed*c-omega*dy, speed*s+omega*dx);
        return;
      }
      hit((a*c-b*s)/dist, (a*s+b*c)/dist, h/dist, R-dist, .4,
          speed*c-omega*dy, speed*s+omega*dx);
    }

    void integrate(double dt) {
      double drag = Math.exp(-.035 * Math.sqrt(vx*vx + vy*vy + vz*vz) * dt);
      vx *= drag;
      vy *= drag;
      vz *= drag;
      x += vx * dt;
      y += vy * dt;
      z += (vz - .5 * G * dt) * dt;
      vz -= G * dt;
      double floor = ground(x, y);
      if (z > floor + R) return;
      double slope = floor > 0 ? Math.copySign(.165 / .564, x - Math.copySign(HUB, x)) : 0;
      double norm = Math.hypot(1, slope);
      hit(slope / norm, 0, 1 / norm, (floor + R - z) / norm, vz < -.65 ? .46 : 0, 0, 0);
      double speed = Math.hypot(vx, vy);
      double damping = speed == 0 ? 0 : Math.max(0, 1 - .95 * dt / speed);
      vx *= damping;
      vy *= damping;
      if (vz < .3) phase = Phase.LOOSE;
    }

    void collide(Ball other) {
      double dx = other.x - x, dy = other.y - y, dz = other.z - z;
      double dist2 = dx*dx + dy*dy + dz*dz;
      if (dist2 >= 4*R*R) return;
      double dist = Math.sqrt(dist2);
      double nx = dist == 0 ? 1 : dx / dist, ny = dist == 0 ? 0 : dy / dist;
      double nz = dist == 0 ? 0 : dz / dist;
      double relative = (other.vx-vx)*nx + (other.vy-vy)*ny + (other.vz-vz)*nz;
      double impulse = Math.max(0, -.775 * relative);
      double shift = R - dist / 2;
      x -= nx*shift; y -= ny*shift; z -= nz*shift;
      other.x += nx*shift; other.y += ny*shift; other.z += nz*shift;
      vx -= nx*impulse; vy -= ny*impulse; vz -= nz*impulse;
      other.vx += nx*impulse; other.vy += ny*impulse; other.vz += nz*impulse;
    }
  }

  private final Profile profile;
  private final List<Ball> balls = new ArrayList<>();
  private final List<Ball> hopper = new ArrayList<>(CAPACITY);
  private double feed, recovery;
  // A cell is one diameter wide. Only adjacent cells can contain contacts.
  private static final int COLS = (int) Math.ceil(X / R) + 2;
  private final Ball[] cells = new Ball[COLS * ((int) Math.ceil(Y / R) + 2)];
  private int positive, negative;

  Field(Profile profile, Drive.State d) {
    this.profile = profile;
    if (!clear(d.x(), d.y(), d.yaw())) throw new IllegalArgumentException("start: move clear of field solids");
    for (var p : profile.loose()) balls.add(new Ball(p.x(), p.y()));
    if (profile.preload()) {
      var held = new Ball(0, 0);
      balls.add(held);
      hopper.add(held);
      held.pickup = 1;
      attach(d);
    }
  }

  List<Piece> pieces() { return balls.stream().map(Ball::snapshot).toList(); }
  Score score() { return new Score(positive, negative); }

  int addFuel(Drive.State d, int count) {
    int before = balls.size();
    count = Math.min(count, MAX_FUEL - before);
    // Fill the nearest empty positions in front first. Spill into the neutral
    // zone when backing up to a wall or loading the full practice arrangement.
    double c = Math.cos(d.yaw()), s = Math.sin(d.yaw());
    for (int i = 0; i < 4 && balls.size() - before < count; ++i) {
      for (int j : new int[]{0, -1, 1, -2, 2}) {
        if (balls.size() - before == count) break;
        double x = .57 + i * .18, y = j * .18;
        place(d, d.x() + c*x - s*y, d.y() + s*x + c*y);
      }
    }
    for (int row = 0; row < 34 && balls.size() - before < count; ++row) {
      double y = (row % 2 == 0 ? 1 : -1) * (.09 + .18 * (row / 2));
      for (int col = 0; col < 30 && balls.size() - before < count; ++col) {
        double x = (col % 2 == 0 ? 1 : -1) * (.09 + .18 * (col / 2));
        place(d, x, y);
      }
    }
    return balls.size() - before;
  }

  private void place(Drive.State d, double x, double y) {
    double c = Math.cos(d.yaw()), s = Math.sin(d.yaw());
    if (Math.abs(x) > X - R || Math.abs(y) > Y - R || ground(x, y) > 0 ||
        (Math.abs((x-d.x())*c + (y-d.y())*s) < LENGTH + R &&
         Math.abs((y-d.y())*c - (x-d.x())*s) < WIDTH + R)) return;
    for (var box : SOLIDS)
      if (Math.abs(x-box.x) < box.halfX + R && Math.abs(y-box.y) < box.halfY + R) return;
    for (var other : balls) {
      double dx = other.x-x, dy = other.y-y;
      if (dx*dx + dy*dy < 4*R*R) return;
    }
    balls.add(new Ball(x, y));
  }

  private void attach(Drive.State d) {
    double c = Math.cos(d.yaw()), s = Math.sin(d.yaw());
    var terrain = terrain(d);
    for (int i = 0; i < hopper.size(); ++i) {
      var held = hopper.get(i);
      double t = held.pickup * held.pickup * (3 - 2 * held.pickup);
      double travel = i == 0 ? feed : 0;
      double slot = -.055 - (i / 3) * .16;
      double local = held.startX * (1-t) + t * (slot + travel * (profile.exitOffset() - slot));
      double lateral = held.startY * (1-t) + t * (i % 3 == 0 ? 0 : i % 3 == 1 ? -.16 : .16);
      double height = held.startZ * (1-t) + t * (.23 + travel * (profile.exitHeight() - .23));
      held.x = d.x() + local*c - lateral*s;
      held.y = d.y() + local*s + lateral*c;
      held.z = height + terrain.height() - local * Math.sin(terrain.pitch());
      held.phase = Phase.HELD;
      held.vx = held.vy = held.vz = 0;
    }
  }

  private void release(Drive.State d, boolean launch, double speed) {
    Ball held = hopper.removeFirst();
    double v = (d.leftMps() + d.rightMps()) / 2 + (launch ? profile.launchMps() * speed : 1.6);
    double tangent = profile.exitOffset() * (d.rightMps() - d.leftMps()) / profile.drive().trackMeters();
    held.vx = v * Math.cos(d.yaw()) - tangent * Math.sin(d.yaw());
    held.vy = v * Math.sin(d.yaw()) + tangent * Math.cos(d.yaw());
    held.vz = launch ? profile.verticalMps() * speed : 0;
    held.phase = launch ? Phase.LAUNCHED : Phase.EJECTED;
    feed = 0;
    recovery = .22;
    // Move the queue forward from its actual positions instead of snapping slots.
    for (var b : hopper) beginPickup(b, d);
  }

  private void beginPickup(Ball b, Drive.State d) {
    double x = b.x - d.x(), y = b.y - d.y();
    b.startX = x * Math.cos(d.yaw()) + y * Math.sin(d.yaw());
    b.startY = y * Math.cos(d.yaw()) - x * Math.sin(d.yaw());
    b.startZ = b.z - terrain(d).height() + b.startX * Math.sin(terrain(d).pitch());
    b.pickup = 0;
  }

  private Transfer transfer(Drive.State d, double dt, boolean on, boolean jam, boolean missing,
                            double rollerV, double feederV, double roller, double feeder) {
    if (!on || jam) {
      attach(d);
      return on ? Transfer.JAMMED : Transfer.DISABLED;
    }
    recovery = Math.max(0, recovery - dt);
    for (Ball b : hopper) b.pickup = Math.min(1, b.pickup + dt / .24);
    if (hopper.size() < CAPACITY && (hopper.isEmpty() || hopper.getLast().pickup == 1)
        && rollerV < 0 && roller < -10 && feederV == 0) {
      double c = Math.cos(d.yaw()), s = Math.sin(d.yaw());
      for (Ball p : balls) {
        if (p.phase != Phase.LOOSE || p.z > ground(p.x, p.y) + .12) continue;
        double x = p.x - d.x(), y = p.y - d.y();
        double u = x*c + y*s, v = y*c - x*s;
        if (u <= 0 || Math.hypot(u - profile.intakeOffset(), v) > profile.radius()) continue;
        hopper.add(p);
        beginPickup(p, d);
        attach(d);
        return Transfer.PICKUP;
      }
    }
    if (hopper.isEmpty()) return Transfer.IDLE;
    double pickup = hopper.getFirst().pickup;
    boolean eject = feederV < 0 && feeder < -10;
    boolean ready = rollerV > 0 && roller >= profile.readyRadPerSec();
    boolean launch = ready && feederV > 0 && feeder >= 10;
    if (pickup == 1 && recovery == 0 && (launch || eject)) {
      feed = Math.min(1, feed + dt * Math.abs(feeder) / 3.1);
    } else feed = Math.max(0, feed - dt * 8);
    attach(d);
    if (feed >= 1) {
      release(d, launch, roller / (12 * profile.rollerRadPerSecPerVolt()));
      return launch ? Transfer.RELEASE : Transfer.EJECT;
    }
    if (hopper.getLast().pickup < 1) return Transfer.PICKUP;
    if (eject || launch) return Transfer.FEEDING;
    if (rollerV <= 0) return feederV > 0 ? Transfer.TOO_SLOW : Transfer.STORED;
    if (!ready) return feederV > 0 ? Transfer.TOO_SLOW : Transfer.PREPARING;
    return missing ? Transfer.NO_FEEDER : Transfer.READY;
  }

  private void free(Ball b, Drive.State d, Box robot, double dt) {
    double sign = Math.copySign(1, b.x);
    if (b.phase == Phase.SCORED) {
      // Guide the piece down the chute and return it to the neutral zone.
      b.returnTime += dt;
      double t = Math.min(1, b.returnTime / .65);
      b.x = sign * (HUB - .72 * t*t);
      b.y *= Math.exp(-10*dt);
      b.z = THROAT - (THROAT - .26) * t;
      if (t == 1) {
        b.phase = Phase.EJECTED;
        b.vx = -sign * 1.7;
        b.vy = .65;
        b.vz = 0;
      }
      return;
    }
    double before = b.z;
    b.integrate(dt);
    double dx = b.x - sign * HUB;
    double radius = Math.hypot(dx, b.y);
    if (b.phase == Phase.CAPTURED) {
      b.x = sign * HUB + dx * Math.exp(-10*dt);
      b.y *= Math.exp(-10*dt);
      b.vx = b.vy = 0;
      if (b.z <= THROAT) {
        b.phase = Phase.SCORED;
        b.returnTime = 0;
        if (sign > 0) positive++; else negative++;
      }
      return;
    }
    if (before >= RIM && b.z < RIM && b.vz < 0 && radius < OPEN - R) {
      b.phase = Phase.CAPTURED;
      return;
    }
    if (b.z > THROAT && b.z < RIM + R && radius < OPEN + R && radius >= OPEN - R) {
      double height = Math.max(0, b.z - RIM);
      double distance = Math.hypot(radius - OPEN, height);
      if (distance < R) {
        double normal = distance == 0 ? 1 : (radius - OPEN) / distance;
        b.hit(dx / radius * normal, b.y / radius * normal, distance == 0 ? 0 : height / distance,
              R-distance, .42, 0, 0);
      }
    }
    for (var box : SOLIDS) b.box(box, 0, 0, 0);
    b.box(robot, d.yaw(), (d.leftMps()+d.rightMps())/2,
          (d.rightMps()-d.leftMps())/profile.drive().trackMeters());
    b.walls();
  }

  private boolean active(Ball p) {
    return p.phase != Phase.HELD && p.phase != Phase.CAPTURED && p.phase != Phase.SCORED;
  }

  Transfer step(Drive.State d, double dt, boolean on, boolean jam, boolean missing,
                double rollerV, double feederV, double roller, double feeder) {
    var robot = new Box(d.x(), d.y(), LENGTH, WIDTH, 0, .31 + terrain(d).height());
    Transfer result = transfer(d, dt, on, jam, missing, rollerV, feederV, roller, feeder);
    Arrays.fill(cells, null);
    for (Ball a : balls) {
      if (a.phase == Phase.HELD) continue;
      if (a.phase != Phase.LOOSE || a.vx != 0 || a.vy != 0 || a.vz != 0 || a.z != R ||
          (Math.abs(a.x - d.x()) < .7 && Math.abs(a.y - d.y()) < .7)) free(a, d, robot, dt);
      if (!active(a)) continue;
      int col = 1 + (int)((a.x + X) / (2*R)), row = 1 + (int)((a.y + Y) / (2*R));
      int index = row * COLS + col;
      for (int dy = -COLS; dy <= COLS; dy += COLS) {
        for (int dx = -1; dx <= 1; ++dx) {
          for (Ball b = cells[index + dy + dx]; b != null; b = b.next) a.collide(b);
        }
      }
      a.next = cells[index];
      cells[index] = a;
    }
    for (Ball a : balls) if (active(a)) {
      a.walls();
      a.z = Math.max(a.z, ground(a.x, a.y) + R);
    }
    return result;
  }
}
