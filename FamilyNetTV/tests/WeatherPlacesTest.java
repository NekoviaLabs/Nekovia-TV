package ru.familynet.tv;

public final class WeatherPlacesTest {
    private static void must(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args) {
        must(WeatherPlaces.query("  Нижний   Новгород ").equals("Нижний Новгород"));
        must(WeatherPlaces.query("Париж, Франция").equals("Париж, Франция"));
        must(WeatherPlaces.label("Весёлый","Весёлый","Ростовская область","Россия").equals("Весёлый, Ростовская область, Россия"));
        must(WeatherPlaces.coords(55.681234,37.891245).equals("55.681234, 37.891245"));
        try{WeatherPlaces.query("Я");throw new AssertionError();}catch(IllegalArgumentException expected){}
        try{WeatherPlaces.coords(Double.NaN,45);throw new AssertionError();}catch(IllegalArgumentException expected){}
        try{WeatherPlaces.coords(91,45);throw new AssertionError();}catch(IllegalArgumentException expected){}
        System.out.println("WeatherPlacesTest passed");
    }
}
