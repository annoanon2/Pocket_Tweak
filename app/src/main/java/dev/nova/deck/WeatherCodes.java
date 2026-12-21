package dev.nova.deck;

/** Plain-language names and glyph groups for WMO weather codes, as Open-Meteo reports them. */
final class WeatherCodes {
    static final int UNKNOWN = 0, CLEAR = 1, PARTLY = 2, CLOUD = 3, FOG = 4, RAIN = 5, SNOW = 6, STORM = 7;
    private WeatherCodes(){}

    static String describe(int code){
        switch(code){
            case 0:return "Clear";
            case 1:return "Mostly clear";
            case 2:return "Partly cloudy";
            case 3:return "Overcast";
            case 45:case 48:return "Fog";
            case 51:case 53:case 55:return "Drizzle";
            case 56:case 57:return "Freezing drizzle";
            case 61:case 63:case 65:return "Rain";
            case 66:case 67:return "Freezing rain";
            case 71:case 73:case 75:case 77:return "Snow";
            case 80:case 81:case 82:return "Showers";
            case 85:case 86:return "Snow showers";
            case 95:return "Thunderstorm";
            case 96:case 99:return "Thunderstorm, hail";
            default:return "Weather";
        }
    }

    static int glyph(int code){
        if(code==0||code==1)return CLEAR;
        if(code==2)return PARTLY;
        if(code==3)return CLOUD;
        if(code==45||code==48)return FOG;
        if(code>=51&&code<=67||code>=80&&code<=82)return RAIN;
        if(code>=71&&code<=77||code==85||code==86)return SNOW;
        if(code>=95&&code<=99)return STORM;
        return code<0?CLOUD:UNKNOWN;
    }
}
