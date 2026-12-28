package io.github.mehdii000.hilarios.bell;

import android.app.*;
import android.content.*;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.*;
import android.util.Log;

/** Posts the made-up notifications. From the PC: tests/bell.sh <kind>. All names and texts are invented. */
public final class Ring extends BroadcastReceiver {
  @Override
  public void onReceive(Context c, Intent i) {
    String k = i.getStringExtra("kind");
    if (k != null) Log.i("HilariOSBell", "ring " + k);
    if (k != null) ring(c.getApplicationContext(), k);
  }

  private static final Handler h = new Handler(Looper.getMainLooper());

  private static Notification.Builder make(Context c, String channel, String title, String text) {
    PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, Bell.class).putExtra("from", "notification"),
        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    return new Notification.Builder(c, channel)
        .setSmallIcon(R.drawable.small)
        .setContentTitle(title)
        .setContentText(text)
        .setContentIntent(open)
        .setAutoCancel(true)
        .setShowWhen(true)
        .setWhen(System.currentTimeMillis());
  }

  private static Notification.Builder talk(Context c, String who, String text) {
    Person p = new Person.Builder().setName(who).build();
    return make(c, "talk", who, text)
        .setCategory(Notification.CATEGORY_MESSAGE)
        .setStyle(new Notification.MessagingStyle(new Person.Builder().setName("Me").build())
                .addMessage(text, System.currentTimeMillis(), p));
  }

  /** A made-up song that makes no sound, to see whether it ends together with its card. */
  private static MediaSession song;

  private static void song() {
    if (song != null) {
      song.release();
      song = null;
    }
  }

  static void ring(Context c, String kind) {
    NotificationManager m = c.getSystemService(NotificationManager.class);
    if (m.getNotificationChannel("talk") == null) {
      NotificationChannel t = new NotificationChannel("talk", "Messages", NotificationManager.IMPORTANCE_HIGH);
      t.setSound(null, null);
      t.enableVibration(false);
      m.createNotificationChannel(t);
      m.createNotificationChannel(new NotificationChannel("mail", "Mail", NotificationManager.IMPORTANCE_DEFAULT));
      m.createNotificationChannel(new NotificationChannel("quiet", "Quiet", NotificationManager.IMPORTANCE_LOW));
    }
    switch (kind) {
      case "message":
        m.notify(1, talk(c, "Lina Test", "Are you coming to the rooftop tonight?").build());
        break;
      case "evening": // for pictures and films
        m.notify(1, talk(c, "Lina", "Are you coming to the rooftop tonight?").build());
        break;
      case "chat": {
        String[] s = {"Hey!", "Look at the sky right now", "Seriously, go outside"};
        for (int n = 0; n < 3; n++) {
          String t = s[n];
          h.postDelayed(() -> m.notify(1, talk(c, "Lina Test", t).build()), n * 900L);
        }
        break;
      }
      case "group": {
        String[] w = {"Lina Test", "Omar Test", "Football Test Group"};
        for (int n = 0; n < 3; n++) {
          int k = n;
          h.postDelayed(() -> m.notify(10 + k, talk(c, w[k], "Made-up message " + (k + 1)).build()), n * 700L);
        }
        break;
      }
      case "long":
        m.notify(2,
            talk(c, "A Really Long Test Name That Never Ends",
                "This text is far too long for two lines, so the island has to cut it off somewhere sensible and must "
                    + "not grow over the whole screen while doing so, whatever language it is in.")
                .build());
        break;
      case "thread":
      case "talkmore": {
        Person p = new Person.Builder().setName("Lina Test").build(),
               o = new Person.Builder().setName("Omar Test").build();
        boolean many = kind.equals("talkmore");
        long t = System.currentTimeMillis();
        Notification.MessagingStyle s =
            new Notification.MessagingStyle(new Person.Builder().setName("Me").build())
                .addMessage("Are you still coming tonight?", t - 4000, p)
                .addMessage("Yes, a bit later", t - 3000, (Person) null)
                .addMessage(
                    "Great! We are on the rooftop, take the stairs at the back because the lift is broken again.",
                    t - 2000, p)
                .addMessage("Bring a jacket, it is windy up here", t - 1000, many ? o : p);
        if (many) s.setConversationTitle("Rooftop Test Group").setGroupConversation(true);
        PendingIntent done = PendingIntent.getBroadcast(
                          c, 2, new Intent(c, Ring.class).putExtra("kind", "clear"), PendingIntent.FLAG_IMMUTABLE),
                      type = PendingIntent.getBroadcast(
                          c, 3, new Intent(c, Ring.class).putExtra("kind", "none"), PendingIntent.FLAG_MUTABLE);
        m.notify(12,
            make(c, "talk", "Lina Test", "Bring a jacket, it is windy up here")
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setStyle(s)
                .addAction(new Notification.Action.Builder(null, "Reply", type)
                        .addRemoteInput(new RemoteInput.Builder("text").build())
                        .build())
                .addAction(new Notification.Action.Builder(null, "Mark as read", done).build())
                .build());
        break;
      }
      case "news":
        m.notify(13,
            make(c, "talk", "Test parcel", "Your made-up parcel arrives today")
                .setStyle(new Notification.BigTextStyle().bigText(
                    "Your made-up parcel arrives today between 14:00 and 16:00.\n\nThe driver will ring twice. If "
                    + "nobody is there, it waits at the test shop around the corner until Friday."))
                .build());
        break;
      case "mail":
        m.notify(3, make(c, "mail", "Test newsletter", "Has a sound but asks for no pop-up").build());
        break;
      case "silent":
        m.notify(4, make(c, "quiet", "Quiet test", "Nobody should notice this one").build());
        break;
      case "private":
        m.notify(5,
            talk(c, "Lina Test", "This text is marked as secret")
                .setVisibility(Notification.VISIBILITY_SECRET)
                .build());
        break;
      case "update":
        m.notify(6, make(c, "talk", "Test score 1 : 0", "Rings once").setOnlyAlertOnce(true).build());
        for (int n = 2; n < 5; n++) {
          int k = n;
          h.postDelayed(()
                            -> m.notify(6,
                                make(c, "talk", "Test score " + k + " : 0", "Changes without ringing")
                                    .setOnlyAlertOnce(true)
                                    .build()),
              n * 1200L);
        }
        break;
      case "timer": {
        long end = System.currentTimeMillis() + 60000;
        m.notify(7,
            make(c, "quiet", "Test timer", "")
                .setWhen(end)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setOngoing(true)
                .setTimeoutAfter(60000)
                .build());
        break;
      }
      case "progress":
        m.notify(8,
            make(c, "quiet", "Test download", "")
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setProgress(100, 40, false)
                .setOngoing(true)
                .setTimeoutAfter(8000)
                .build());
        break;
      case "call":
      case "alarm": {
        boolean call = kind.equals("call");
        PendingIntent full = PendingIntent.getActivity(c, 1,
                          new Intent(c, Full.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                          PendingIntent.FLAG_IMMUTABLE),
                      no = PendingIntent.getBroadcast(
                          c, 2, new Intent(c, Ring.class).putExtra("kind", "clear"), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b =
            make(c, "talk", call ? "Lina Test" : "Test alarm", call ? "Made-up incoming call" : "Made-up alarm")
                .setCategory(call ? Notification.CATEGORY_CALL : Notification.CATEGORY_ALARM)
                .setFullScreenIntent(full, true)
                .setOngoing(true)
                .setTimeoutAfter(9000);
        if (!call) {
          b.addAction(new Notification.Action.Builder(null, "Snooze", no).build());
          b.addAction(new Notification.Action.Builder(null, "Stop", no).build());
        }
        if (call)
          b.setStyle(Notification.CallStyle.forIncomingCall(
              new Person.Builder().setName("Lina Test").setImportant(true).build(), no, full));
        m.notify(9, b.build());
        break;
      }
      case "hangup":
        InCall.hangUp(c);
        break;
      case "callover":
        InCall.end();
        break;
      case "song": {
        song();
        MediaSession s = song = new MediaSession(c, "bell");
        s.setCallback(new MediaSession.Callback() {
          @Override
          public void onPause() {
            Log.i("HilariOSBell", "song paused");
            song();
          }
          @Override
          public void onStop() {
            Log.i("HilariOSBell", "song stopped");
            song();
          }
        });
        s.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Night Tide")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "The Test Band")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, 214000)
                .build());
        s.setPlaybackState(
            new PlaybackState.Builder().setActions(0x37F).setState(PlaybackState.STATE_PLAYING, 0, 1).build());
        s.setActive(true);
        h.postDelayed(Ring::song, 45000);
        break;
      }
      case "clear":
        song();
        h.removeCallbacksAndMessages(null);
        m.cancelAll();
    }
  }
}
