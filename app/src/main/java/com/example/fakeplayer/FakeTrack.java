package com.example.fakeplayer;

/** Pure fake metadata. There is no audio file behind it. */
public class FakeTrack {
    public final String title;
    public final String artist;
    public final String album;
    public final int durationSec;

    public FakeTrack(String title, String artist, String album, int durationSec) {
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.durationSec = durationSec;
    }
}
