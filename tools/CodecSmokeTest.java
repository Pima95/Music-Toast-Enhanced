// SPDX-License-Identifier: Apache-2.0
import io.github.pima95.musictoastenhanced.audio.FfmpegDecoder;
import io.github.pima95.musictoastenhanced.audio.BundledFfmpeg;
import io.github.pima95.musictoastenhanced.music.LocalTrackLibrary;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Real-media regression using packaged FFmpeg or an explicitly configured development executable. */
public class CodecSmokeTest {
    // Original synthetic tone; no MP3 encoder needed on the test host.
    private static final String MP3_FIXTURE = "SUQzBAAAAAAAIlRTU0UAAAAOAAADTGF2ZjYxLjcuMTAzAAAAAAAAAAAAAAD/4zjAAAAAAAAAAAAASW5mbwAAAA8AAAAGAAACiABxcXFxcXFxcXFxcXFxcXFxjo6Ojo6Ojo6Ojo6Ojo6Ojo6qqqqqqqqqqqqqqqqqqqqqx8fHx8fHx8fHx8fHx8fHx8fj4+Pj4+Pj4+Pj4+Pj4+Pj4/////////////////////8AAAAATGF2YzYxLjE5AAAAAAAAAAAAAAAAJANwAAAAAAAAAogbFf3FAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAD/4xjEAAxIkpR5TwAABAkoAve973ve9KUpSlKUve79/ffvEqny3i3ibi5lzVYbEAIBisH3//5T39H+BDnP9ComhzhZxDf8ZUT/4xjECQ7w8pABlFAAKjlCFv8G3g/UD3IAMqIk4B8TAcyOsDvUw98CUAqAqKwihFf/kI9HpEPh8Cv+EgaEoSBq///+TQdEDYL/4xjECAyYpkQB1gAAg6YCIAAMDYQgMLYSgMMI9gMY/9gMqQ6AMUIPgMFIKgFALhfMBQAoZFHA9f///izADACBmQMAYBQMCgH/4xjEEA0YpjwBVgAAQCgSQMU42wMhp6wOovGwN/QmAUAsAKCsDBOAMA0BoKADMRNiCgDMXDCDDANmNS8YlH9BY5AuccQgjXn/4xjEFhIpHq2RlFAAPj2APBDnkOC/QGJCCAdVqnvgRAIhfAtCWKi//yw2JR6UIzy3/SFWGgk3/1mQqKIc3/9dCnAIzaqvFCr/4xjECAqoqbw5wxgAkwpqpquzMdDAQEYUBEwMAgKkwEFQ34iPCVx7/O/7P87//0pMQU1FMy4xMDCqqqqqqqqqqqqqqqqqqqo=";

    // Original 1.5 s stereo sine, encoded once using libvorbis. Never run
    // the bundled experimental encoder, even to generate test input.
    private static final String OGG_FIXTURE =
            "T2dnUwACAAAAAAAAAAACuJOKAAAAACPkdzABHgF2b3JiaXMAAAAAAkSsAAAAAAAAgLUBAAAAAAC4AU9nZ1MAAAAAAAAAAAAAAriT" +
            "igEAAAATE6pdET////////////////////8HA3ZvcmJpcwwAAABMYXZmNjEuNy4xMDMBAAAAHwAAAGVuY29kZXI9TGF2YzYxLjE5" +
            "LjEwMSBsaWJ2b3JiaXMBBXZvcmJpcyVCQ1YBAEAAACRzGCpGpXMWhBAaQlAZ4xxCzmvsGUJMEYIcMkxbyyVzkCGkoEKIWyiB0JBV" +
            "AABAAACHQXgUhIpBCCGEJT1YkoMnPQghhIg5eBSEaUEIIYQQQgghhBBCCCGERTlokoMnQQgdhOMwOAyD5Tj4HIRFOVgQgydB6CCE" +
            "D0K4moOsOQghhCQ1SFCDBjnoHITCLCiKgsQwuBaEBDUojILkMMjUgwtCiJqDSTX4GoRnQXgWhGlBCCGEJEFIkIMGQcgYhEZBWJKD" +
            "Bjm4FITLQagahCo5CB+EIDRkFQCQAACgoiiKoigKEBqyCgDIAAAQQFEUx3EcyZEcybEcCwgNWQUAAAEACAAAoEiKpEiO5EiSJFmS" +
            "JVmSJVmS5omqLMuyLMuyLMsyEBqyCgBIAABQUQxFcRQHCA1ZBQBkAAAIoDiKpViKpWiK54iOCISGrAIAgAAABAAAEDRDUzxHlETP" +
            "VFXXtm3btm3btm3btm3btm1blmUZCA1ZBQBAAAAQ0mlmqQaIMAMZBkJDVgEACAAAgBGKMMSA0JBVAABAAACAGEoOogmtOd+c46BZ" +
            "DppKsTkdnEi1eZKbirk555xzzsnmnDHOOeecopxZDJoJrTnnnMSgWQqaCa0555wnsXnQmiqtOeeccc7pYJwRxjnnnCateZCajbU5" +
            "55wFrWmOmkuxOeecSLl5UptLtTnnnHPOOeecc84555zqxekcnBPOOeecqL25lpvQxTnnnE/G6d6cEM4555xzzjnnnHPOOeecIDRk" +
            "FQAABABAEIaNYdwpCNLnaCBGEWIaMulB9+gwCRqDnELq0ehopJQ6CCWVcVJKJwgNWQUAAAIAQAghhRRSSCGFFFJIIYUUYoghhhhy" +
            "yimnoIJKKqmooowyyyyzzDLLLLPMOuyssw47DDHEEEMrrcRSU2011lhr7jnnmoO0VlprrbVSSimllFIKQkNWAQAgAAAEQgYZZJBR" +
            "SCGFFGKIKaeccgoqqIDQkFUAACAAgAAAAABP8hzRER3RER3RER3RER3R8RzPESVREiVREi3TMjXTU0VVdWXXlnVZt31b2IVd933d" +
            "933d+HVhWJZlWZZlWZZlWZZlWZZlWZYgNGQVAAACAAAghBBCSCGFFFJIKcYYc8w56CSUEAgNWQUAAAIACAAAAHAUR3EcyZEcSbIk" +
            "S9IkzdIsT/M0TxM9URRF0zRV0RVdUTdtUTZl0zVdUzZdVVZtV5ZtW7Z125dl2/d93/d93/d93/d93/d9XQdCQ1YBABIAADqSIymS" +
            "IimS4ziOJElAaMgqAEAGAEAAAIriKI7jOJIkSZIlaZJneZaomZrpmZ4qqkBoyCoAABAAQAAAAAAAAIqmeIqpeIqoeI7oiJJomZao" +
            "qZoryqbsuq7ruq7ruq7ruq7ruq7ruq7ruq7ruq7ruq7ruq7ruq7ruq4LhIasAgAkAAB0JEdyJEdSJEVSJEdygNCQVQCADACAAAAc" +
            "wzEkRXIsy9I0T/M0TxM90RM901NFV3SB0JBVAAAgAIAAAAAAAAAMybAUy9EcTRIl1VItVVMt1VJF1VNVVVVVVVVVVVVVVVVVVVVV" +
            "VVVVVVVVVVVVVVVVVVVVVVVN0zRNEwgNWQkAkAEAkBBTLS3GmgmLJGLSaqugYwxS7KWxSCpntbfKMYUYtV4ah5RREHupJGOKQcwt" +
            "pNApJq3WVEKFFKSYYyoVUg5SIDRkhQAQmgHgcBxAsixAsiwAAAAAAAAAkDQN0DwPsDQPAAAAAAAAACRNAyxPAzTPAwAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAABA0jRA8zxA8zwAAAAAAAAA" +
            "0DwP8DwR8EQRAAAAAAAAACzPAzTRAzxRBAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAABA0jRA8zxA8zwAAAAAAAAAsDwP8EQR0DwRAAAAAAAAACzPAzxRBDzRAwAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAEAAA" +
            "EOAAABBgIRQasiIAiBMAcEgSJAmSBM0DSJYFTYOmwTQBkmVB06BpME0AAAAAAAAAAAAAJE2DpkHTIIoASdOgadA0iCIAAAAAAAAA" +
            "AAAAkqZB06BpEEWApGnQNGgaRBEAAAAAAAAAAAAAzzQhihBFmCbAM02IIkQRpgkAAAAAAAAAAAAAAAAAAAAAAAAAAAAACAAAGHAA" +
            "AAgwoQwUGrIiAIgTAHA4imUBAIDjOJYFAACO41gWAABYliWKAABgWZooAgAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAIAAAYcAAACDChDBQashIAiAIAcCiKZQHHsSzgOJYFJMmyAJYF0DyApgFE" +
            "EQAIAAAocAAACLBBU2JxgEJDVgIAUQAABsWxLE0TRZKkaZoniiRJ0zxPFGma53meacLzPM80IYqiaJoQRVE0TZimaaoqME1VFQAA" +
            "UOAAABBgg6bE4gCFhqwEAEICAByKYlma5nmeJ4qmqZokSdM8TxRF0TRNU1VJkqZ5niiKommapqqyLE3zPFEURdNUVVWFpnmeKIqi" +
            "aaqq6sLzPE8URdE0VdV14XmeJ4qiaJqq6roQRVE0TdNUTVV1XSCKpmmaqqqqrgtETxRNU1Vd13WB54miaaqqq7ouEE3TVFVVdV1Z" +
            "Bpimaaqq68oyQFVV1XVdV5YBqqqqruu6sgxQVdd1XVmWZQCu67qyLMsCAAAOHAAAAoygk4wqi7DRhAsPQKEhKwKAKAAAwBimFFPK" +
            "MCYhpBAaxiSEFEImJaXSUqogpFJSKRWEVEoqJaOUUmopVRBSKamUCkIqJZVSAADYgQMA2IGFUGjISgAgDwCAMEYpxhhzTiKkFGPO" +
            "OScRUoox55yTSjHmnHPOSSkZc8w556SUzjnnnHNSSuacc845KaVzzjnnnJRSSuecc05KKSWEzkEnpZTSOeecEwAAVOAAABBgo8jm" +
            "BCNBhYasBABSAQAMjmNZmuZ5omialiRpmud5niiapiZJmuZ5nieKqsnzPE8URdE0VZXneZ4oiqJpqirXFUXTNE1VVV2yLIqmaZqq" +
            "6rowTdNUVdd1XZimaaqq67oubFtVVdV1ZRm2raqq6rqyDFzXdWXZloEsu67s2rIAAPAEBwCgAhtWRzgpGgssNGQlAJABAEAYg5BC" +
            "CCFlEEIKIYSUUggJAAAYcAAACDChDBQashIASAUAAIyx1lprrbXWQGettdZaa62AzFprrbXWWmuttdZaa6211lJrrbXWWmuttdZa" +
            "a6211lprrbXWWmuttdZaa6211lprrbXWWmuttdZaa6211lprrbXWWmstpZRSSimllFJKKaWUUkoppZRSSgUA+lU4APg/2LA6wknR" +
            "WGChISsBgHAAAMAYpRhzDEIppVQIMeacdFRai7FCiDHnJKTUWmzFc85BKCGV1mIsnnMOQikpxVZjUSmEUlJKLbZYi0qho5JSSq3V" +
            "WIwxqaTWWoutxmKMSSm01FqLMRYjbE2ptdhqq7EYY2sqLbQYY4zFCF9kbC2m2moNxggjWywt1VprMMYY3VuLpbaaizE++NpSLDHW" +
            "XAAAd4MDAESCjTOsJJ0VjgYXGrISAAgJACAQUooxxhhzzjnnpFKMOeaccw5CCKFUijHGnHMOQgghlIwx5pxzEEIIIYRSSsaccxBC" +
            "CCGEkFLqnHMQQgghhBBKKZ1zDkIIIYQQQimlgxBCCCGEEEoopaQUQgghhBBCCKmklEIIIYRSQighlZRSCCGEEEIpJaSUUgohhFJC" +
            "CKGElFJKKYUQQgillJJSSimlEkoJJYQSUikppRRKCCGUUkpKKaVUSgmhhBJKKSWllFJKIYQQSikFAAAcOAAABBhBJxlVFmGjCRce" +
            "gEJDVgIAZAAAkKKUUiktRYIipRikGEtGFXNQWoqocgxSzalSziDmJJaIMYSUk1Qy5hRCDELqHHVMKQYtlRhCxhik2HJLoXMOAAAA" +
            "QQCAgJAAAAMEBTMAwOAA4XMQdAIERxsAgCBEZohEw0JweFAJEBFTAUBigkIuAFRYXKRdXECXAS7o4q4DIQQhCEEsDqCABByccMMT" +
            "b3jCDU7QKSp1IAAAAAAADQDwAACQXAAREdHMYWRobHB0eHyAhIiMkAgAAAAAABkAfAAAJCVAREQ0cxgZGhscHR4fICEiIyQBAIAA" +
            "AgAAAAAggAAEBAQAAAAAAAIAAAAEBE9nZ1MAAECuAAAAAAAAAriTigIAAABg7wBlLSdZOzk4ODo5OTk7ODY7ODk5Ojk8Oj08Ozo7" +
            "PTg7OTk6Ojw6ODw7Ojs7ODs8OEzbK12ru2l7pWt1t07UrQUVCAAAIGIV+/w1jx8/fhwfjUaj0Wg0CjqoPQdv0p5bXAUmMKg9B2/S" +
            "nltcBSbwgu31egEAICgAAAAAAAAAAAAAAAAAAICoxUFQw25zdLQ5SmU9ADAx05ibaMx1ep1Wo9XoNT179OzR7XQ73aZt2lQAfri9" +
            "WBcpc6kwMXf8meBwe7EuUuZSYWLu+DMBLAEAAAAAAAABAAAAAAAAAAAAoKwUAKBqTDUaEwEAQAZ+uL1YVynzFmXCzv0NHG4v1lXK" +
            "vEWZsHN/A7AEAAAAAAAAAAAAAAAAAAAAAEA0kAFACDOt0JkCAAB+uL1YVynzVm3Czv0JDrcX6ypl3qpN2Lk/ASwBAAAAAAAAAAAA" +
            "AAAAAAAAAFDJKgDopEGnkRIAAH64vdhXqfMWbcLJrQkOtxf7KnXeok04uTUBLAEAAAAAAAAAAAAAAAAAAAAAoEEJQGJpMNWbAAAA" +
            "fri9WFcp84gyMU783cDh9mJdpcwjysQ48XcDsAQAAAAAAAAAAAAAAAAAAAAAQLUsAECrmgkzrQAAAH64vVhXKfMWYcKOPxMcbi/W" +
            "Vcq8RZiw488EsAQAAAAAAAAAAAAAAAAAAAAAQDYQAUBIE1NLnTkAAH643do3qetRacKOPxs43G7tm9T1qDRhx58NwBIAAAAAAAAA" +
            "AAAAAAAAAAAAAEVNCQCKTqs3MZMAAH64vdhXqfMWYcKJPxs43F7sq9R5izDhxJ8NwBIAAAAAAAAAAAAAAAAAAAAAAEW1BABFL011" +
            "phIAAH64vVgXKfOIMjHu+LOBw+3FukiZR5SJccefDcASAAAAAABAAAAAAAAAAAAAAADZYCQAKU1VjTABAABwfrjdWjcp8xFlwo4/" +
            "Exxut9ZNynxEmbDjzwSwBAAAAAAAAAAAAAAAAAAAAABANSoAoFWwMFUEAAB+uN1aNynzEWXCzv0JDrdb6yZlPqJM2Lk/ASwBAAAA" +
            "AAAAAAAAAAAAAAAAAKAhAUBggRYjAAB+uL1YVylzqTYxd+5v4HB7sa5S5lJtYu7c3wAsAQAAAAAABAAAAAAAAAAAAABQiSoAaIQw" +
            "MVEkAACQAX643Vo3KfMRacLO/Q0cbrfWTcp8RJqwc38DsAQAAAAAAAAAAAAAAAAAAAAAQDSYCUAKU6FgAgAAfrjd2jep6xFpwo4/" +
            "Gzjcbu2b1PWINGHHnw3AEgAAAAAAAAAAAAAAAAAAAAAAZbUAAFUr9FpTAQAAfri92Fep8xZhwo4/GzjcXuyr1HmLMGHHnw3AEgAA" +
            "AAAAAAAAAAAAAAAAAAAAZU0BAKpOpzU1EwAAfrjdWjcp8xFpws79Axxut9ZNynxEmrBz/wCwBAAAAAAAEAAAAAAAAAAAAABA1MoA" +
            "IITBoDGaAwAABH64vVhXKfMWacLO/Q0cbi/WVcq8RZqwc38DsAQAAAAAAAAAAAAAAAAAAAAAQKUsAUCjmktzvQQAAH64vahXKf2I" +
            "MjBObm3gcHtRr1L6EWVgnNzaACwBAAAAAAAEAQAAAAAAAAAAAEDDEoDE0lRrogMAAHAEAH64vVhXKfMWbcLO/QkOtxfrKmXeok3Y" +
            "uT8BLAIAAAAAAAAAAAAAAAAAAAAAQDUrAEADvTSaqFIAAAB+uN1aNylzF2Vi7PizgcPt1rpJmbsoE2PHnw3AIgAAAAAAAAEAAAAA" +
            "AAAAAAAAZAMRACAjpJlG0ZsCAABkfri9WBcp84gyMe74c4DD7cW6SJlHlIlxx58DwBIAAAAAAAAQAAAAAAAAAAAAAIpKCQCKRqfq" +
            "TSQAAAEAfrjd2jepaxdhYuz4s4HD7da+SV27CBNjx58NwBIAAAAAAEAAAAAAAAAAAAAAAEU9AUAxmustLQEAAAx+uN3aN6nrEWnC" +
            "yf0NHG639k3qekSacHJ/A7AEAAAAAAAQAAAAAAAAAAAAAEDWAwApjZaWJpYAAAAGfri9WBcp84g0MU7ub+Bwe7EuUuYRaWKc3N8A" +
            "LAEAAAAAAAABAAAAAAAAAAAAoKwUAKDVWBoNBgEAQAB+uL1YVynzqDYxdm5t4HB7sa5S5lFtYuzc2gAsAQAAAAAABAEAAAAAAAAA" +
            "AAAgGsoAIISF0dTMCAAAEMgAfri9WFcp81Ztwsn9Cg63F+sqZd6qTTi5XwEsAgAAAAAAAAAAAAAAAAAAAABAjSoAsEGHUZVIAAB+" +
            "uL1YVynzVmXCzv0JDrcX6ypl3qpM2Lk/ASwBAAAAAAAAAQAAAAAAAAAAACAazgQghaW5wcIAAAABAH64vVhXKfMWZcLO/Q0cbi/W" +
            "Vcq8RZmwc38DsAQAAAAAAAAAAAAAAAAAAAAAQLUsAECrtbA00QsAAH643do3qetRYcKOPxs43G7tm9T1qDBhx58NwBIAAAAAAAAA" +
            "AAAAAAAAAAAAAFkrAgDSYGpqsAQAAH64vdhXqfMWacLO/Q0cbi/2Veq8RZqwc38DsAQAAAAAAAAEAAAAAAAAAAAAgKKmBABFZ6pY" +
            "WAAAQAB+uL1YVynziDAxTvyZ4HB7sa5S5hFhYpz4MwEsAQAAAAAAAAAAAAAAAAAAAABQVEsAUPQmRq2pBAAAfrjdWjcp84gyMU/u" +
            "b+Bwu7VuUuYRZWKe3N8ALAEAAAAAAAQBAAAAAAAAAAAAIBuMBCCluYLWBAAAwJABfri9WFcp84g2MXbuT3C4vVhXKfOINjF27k8A" +
            "SwAAAAAAAEAAAAAAAAAAAAAAqEYFAPTCKLWKAAAgAH64vdhXqfMWbcLOrQkOtxf7KnXeok3YuTUBLAEAAAAAAAAAAAAAAAAAAAAA" +
            "oAEBQGChN9GYAgAAfrjdWjcpcxdlYpz4u4HD7da6SZm7KBPjxN8NwCIAAAAAAAAAAAAAAAAAAAAAAFSKEgDYoFHMteYaCQAAfri9" +
            "WFcp8xZhwok/ExxuL9ZVyrxFmHDizwSwBAAAAAAAAAQAAAAAAAAAAACAaDATgBSmBhOtGQAABAB+uL3YV6nzqDQxdvzZwOH2Yl+l" +
            "zqPSxNjxZwOwBAAAAAAAAAAAAAAAAAAAAABAWS8AQNVrTIzmAgAAfrjd2jep6xFhwok/Gzjcbu2b1PWIMOHEnw3AEgAAAAAAABAA" +
            "AAAAAAAAAAAAykoBAKpOMdObCAAAMgB+uL3YV6nziDIxdu5v4HB7sa9S5xFlYuzc3wAsAQAAAAAAAAEAAAAAAAAAAAAgamUAEMJE" +
            "Y4YlAAAEAH64vVhXKfNWZcLO/QkOtxfrKmXeqkzYuT8BLAEAAAAAAAAAAAAAAAAAAAAAUCmrAKBRMTPTSgAAfri92Fep86gyMXbu" +
            "V3C4vdhXqfOoMjF27lcASwAAAAAAAEEAAAAAAAAAAAAApIYlAImFqhEmAAAAhgx+uL1YVylziTYxd+5v4HB7sa5S5hJtYu7c3wAs" +
            "AQAAAAAABAEAAAAAAAAAAACgmhUA0EqpNVUFAABgCAB+uL3YV6nzFmnCzv0JDrcX+yp13iJN2Lk/ASwBAAAAAAAAAAAAAAAAAAAA" +
            "AJANRAAQ0gRL1RwAAE9nZ1MABGYCAQAAAAAAAriTigMAAABJcUi6Fjo5Ozs6OD06Ojo5PTk5Ozo4Ozg6i1J+uN3aN6nrUWnCjj8b" +
            "ONxu7ZvU9ag0YcefDcASAAAAAAAAEAAAAAAAAAAAAACKSgkAigaNxkQCAJABfri92Fep8xZhwo4/GzjcXuyr1HmLMGHHnw3AEgAA" +
            "AAAAAAAAAAAAAAAAAAAARb0EAEVvVMzMJQAAfri9WFcp84g0MU7uH+Bwe7GuUuYRaWKc3D8ALAEAAAAAAAQAAAAAAAAAAAAAkLUj" +
            "AUhpNFVNzAAAABx+uN1aNynzEWnCzv0NHG631k3KfESasHN/A7AEAAAAAAAABAAAAAAAAAAAAIBqUQCAVjHTmOgEAAAZAH64vahX" +
            "Kf2INDB27m/gcHtRr1L6EWlg7NzfACwBAAAAAAAAAQAAAAAAAAAAAEBDAoDAwkxjrgcAgAB+uL1YVynzFmXCjj8VHG4v1lXKvEWZ" +
            "sONPBbAEAAAAAAAAAAAAAAAAAAAAAEBFFQA0wmChCAkAAH64vVhXKfOoMjF2/JngcHuxrlLmUWVi7PgzASwCAAAAAAAABAAAAAAA" +
            "AAAAAIBoOBMABKSw1FoYTAAAIAN+uN1aNynzEWnCiT8bONxurZuU+Yg04cSfDcASAAAAAABAAAAAAAAAAAAAAABltQAArdYcnVEA" +
            "AAAGfri92Fep84gwMXb82cDh9mJfpc4jwsTY8WcDsAQAAAAAAAAAAAAAAAAAAAAAQFkTAKAaLEzMLAAAAH643do3qesRacLJ/Q0c" +
            "brf2Tep6RJpwcn8DsAQAAAAAAAAEAAAAAAAAAAAAgKhJAIRisDAztQAAgAx+uL1YVynzFmnCzv0NHG4v1lXKvEWasHN/A7AEAAAA" +
            "AAAAAAAAAAAAAAAAAEBRLQFAo7XQGI0SAAB+uL1YVynziDIxTu5PcLi9WFcp84gyMU7uTwBLAAAAAAAAQQAAAAAAAAAAAADIhiMB" +
            "SGmpMzM1AAAAOAIAfri9WFcp84g2MXbuV3C4vVhXKfOINjF27lcASwAAAAAAAEAAAAAAAAAAAAAAqKsAgB6DQSAAAMgAfrjdWlcp" +
            "cxdlYpzcn+Bwu7WuUuYuysQ4uT8BLAEAAAAAAAAAAAAAAAAAAAAAkA0JAAILC6OFEQAAfri9WFcp84gyMXbub+Bwe7GuUuYRZWLs" +
            "3N8ALAEAAAAAAAABAAAAAAAAAAAAoFKUAKBRLE1MdRIAgAB+uL1YVynzFmHCjj8THG4v1lXKvEWYsOPPBLAEAAAAAAAAAAAAAAAA" +
            "AAAAAEBROxOAFKaWpuZmAAAAfrjd2jep6xFpwo4/Gzjcbu2b1PWINGHHnw3AEgAAAAAAAAAAAAAAAAAAAAAAZb0AAFVvwNwcAAB+" +
            "uL1YVylziTAxT/zZwOH2Yl2lzCXCxDzxZwOwBAAAAAAAAAQAAAAAAAAAAACAslIAgKrR6hQTAQBAAH643Vo3KfMRZcLO/Q0cbrfW" +
            "Tcp8RJmwc38DsAQAAAAAAAAAAAAAAAAAAAAAQDSQAUAIM4liCgAAfri9qFcp/agyME7uT3C4vahXKf2oMjBO7k8AiwAAAAAAAAAA" +
            "AAAAAAAAAAAAUMkqALBBJy20qBIAAF54vQ5df98RjzfGCRUUXq9D1993xOONcUIFEwAAqKqqAAAAAAIAAAAAQJQBQKXp2bNHj243" +
            "nWo1tKpiYhSK1KIIVSpK2zOd6mrSVpOq1BRevz4eH6LR6GC/3y8UCuvj8RiNRqd0+v1CofD6eHwcjY5O6fdXagpvr493fDQaHez3" +
            "V3nr9fF4DAH6AAH+ldw8V0XiXaxPOMBXcvNcFYl3sT7hAPHaGzAQAAAAAAAAAAAAAAAAAGCzgNqsVtOGVSymFSpNt23SVkfPTqfb" +
            "dppu20m3OulWJ61Gq1GiFAoC";

    public static void main(String[] args) throws Exception {
        Path game = Files.createTempDirectory("mte-codecs");
        try {
            Path root = LocalTrackLibrary.directory(game);
            String executable = FfmpegDecoder.executable(game);
            if (Boolean.getBoolean("musictoastenhanced.requireBundled") && !BundledFfmpeg.owns(executable))
                throw new AssertionError("System decoder used instead of packaged decoder");
            String expectedPlatform = System.getProperty("musictoastenhanced.expectedCodecPlatform", "");
            if (!expectedPlatform.isEmpty() && (!BundledFfmpeg.owns(executable)
                    || !expectedPlatform.equals(BundledFfmpeg.platform())))
                throw new AssertionError("Wrong packaged architecture: expected " + expectedPlatform
                        + ", actual " + BundledFfmpeg.platform());
            System.out.println("Codec backend: " + (BundledFfmpeg.owns(executable) ? "bundled " + BundledFfmpeg.platform() : "external"));
            // Trusted, already selected executable: capture actual version, build flags and library versions.
            var version = new ProcessBuilder(executable, "-nostdin", "-version");
            BundledFfmpeg.configure(version, executable);
            // Do not inherit Gradle's console handles or conflate a cold-start
            // timeout with a native exit. The probe must still actually pass.
            String versionOutput = DecoderTestProcess.run(version, "Decoder version probe", 60);
            if (versionOutput.isBlank()) throw new AssertionError("Decoder version probe returned no output");
            System.out.print(versionOutput);
            Path invalid = Files.writeString(root.resolve("invalid.ogg"), "Not an audio file.");
            try {
                Path unexpected = FfmpegDecoder.convert(new LocalTrackLibrary.Source(invalid, null), game);
                Files.deleteIfExists(unexpected);
                throw new AssertionError("Invalid media unexpectedly converted");
            } catch (java.io.IOException expected) {
                System.out.println("Invalid media rejected");
            }
            if ("windows-appcontainer".equals(System.getProperty("musictoastenhanced.decoderIsolation"))) {
                String key = "musictoastenhanced.windowsHelperSha256", previous = System.getProperty(key);
                Path valid = root.resolve("helper-rejection.mp3");
                writeMp3Fixture(valid);
                try {
                    System.setProperty(key, "0".repeat(64));
                    try {
                        Path unexpected = FfmpegDecoder.convert(new LocalTrackLibrary.Source(valid, null), game);
                        Files.deleteIfExists(unexpected);
                        throw new AssertionError("Wrong Windows helper hash accepted");
                    } catch (java.io.IOException expected) {
                        if (!expected.getMessage().contains("Windows helper hash mismatch")) throw expected;
                    }
                    System.out.println("Windows isolation refused incorrect helper hash without compatibility fallback");
                } finally {
                    if (previous == null) System.clearProperty(key); else System.setProperty(key, previous);
                    Files.deleteIfExists(valid);
                }
            }
            for (String extension : List.of("mp3", "mp4", "mov")) {
                Path media = root.resolve("Test file " + extension + "." + extension);
                if (extension.equals("mp3")) {
                    writeMp3Fixture(media);
                } else {
                    var builder = new ProcessBuilder(executable, "-nostdin", "-loglevel", "error", "-y",
                            "-f", "lavfi", "-i", "sine=frequency=440:duration=1.5", "-c:a", "aac", media.toString());
                    BundledFfmpeg.configure(builder, executable);
                    DecoderTestProcess.run(builder, "Fixture generation (" + extension + ")", 60);
                }
                verify(new LocalTrackLibrary.Source(media, null), game);
                if (extension.equals("mov")) {
                    Path archive = root.resolve("Album.zip");
                    try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
                        zip.putNextEntry(new ZipEntry("Music/test.mov"));
                        Files.copy(media, zip);
                        zip.closeEntry();
                    }
                    verify(new LocalTrackLibrary.Source(archive, "Music/test.mov"), game);
                }
            }
            // Simulate the legacy OGG and the new PCM import lifecycle.
            Path imported = root.resolve("MTE-imported.ogg");
            writeOggFixture(imported);
            var importedSource = new LocalTrackLibrary.Source(imported, null);
            var nativeOgg = FfmpegDecoder.snapshotNative(importedSource, () -> false);
            if (nativeOgg == null || !nativeOgg.vorbis() || Files.mismatch(imported, nativeOgg.file()) != -1
                    || Math.abs(nativeOgg.duration() - 1.5) > 0.20)
                throw new AssertionError("Native OGG snapshot failed");
            Files.delete(nativeOgg.file());
            Path nativeZip = root.resolve("native.zip");
            try (var zip = new ZipOutputStream(Files.newOutputStream(nativeZip))) {
                zip.putNextEntry(new ZipEntry("Music/test.ogg"));
                Files.copy(imported, zip);
                zip.closeEntry();
            }
            var fromZip = FfmpegDecoder.snapshotNative(new LocalTrackLibrary.Source(nativeZip, "Music/test.ogg"), () -> false);
            if (fromZip == null || Files.mismatch(imported, fromZip.file()) != -1)
                throw new AssertionError("Native ZIP snapshot failed");
            Files.delete(fromZip.file());
            Path nativeWav = root.resolve("native.wav");
            writePcmFixture(nativeWav);
            var pcmNative = FfmpegDecoder.snapshotNative(new LocalTrackLibrary.Source(nativeWav, null), () -> false);
            if (pcmNative == null || pcmNative.vorbis() || Files.mismatch(nativeWav, pcmNative.file()) != -1
                    || Math.abs(pcmNative.duration() - 0.25) > 0.001)
                throw new AssertionError("Native WAV snapshot failed");
            Files.delete(pcmNative.file());
            Path damaged = root.resolve("damaged.ogg");
            byte[] data = Files.readAllBytes(imported);
            data[data.length - 1] ^= 1;
            Files.write(damaged, data);
            try {
                var bad = FfmpegDecoder.snapshotNative(new LocalTrackLibrary.Source(damaged, null), () -> false);
                if (bad != null) Files.delete(bad.file());
                throw new AssertionError("Native Ogg CRC corruption accepted");
            } catch (java.io.IOException expected) {}
            try {
                FfmpegDecoder.snapshotNative(importedSource, () -> true);
                throw new AssertionError("Cancelled native snapshot accepted");
            } catch (java.io.InterruptedIOException expected) {}
            System.out.println("Native OGG, ZIP OGG and canonical PCM WAV snapshots preserved original bytes; CRC and cancellation checks passed");
            Path wave = FfmpegDecoder.convert(importedSource, game);
            try {
                verifyPcm(wave, 1.5);
                var convertedNative = FfmpegDecoder.snapshotNative(new LocalTrackLibrary.Source(wave, null), () -> false);
                if (convertedNative == null || convertedNative.vorbis() || Files.mismatch(wave, convertedNative.file()) != -1)
                    throw new AssertionError("Normalized WAV cannot play natively");
                Files.delete(convertedNative.file());
                io.github.pima95.musictoastenhanced.audio.DecodedOutputTest.verify(imported, wave, root);
                System.out.println("Legacy OGG -> PCM, normalized WAV native playback and byte preservation passed");
            } finally { Files.deleteIfExists(wave); }
            io.github.pima95.musictoastenhanced.music.OfflineImportTest.verify(game, root.resolve("Test file mp3.mp3"), imported);
            System.out.println("MP3, MP4, MOV, ZIP MOV and OGG-to-PCM conversion passed");
            // Only synthetic conversions in this JVM; all explicitly deleted output files
            // and copied inputs must have been removed from the current session.
            try (var files = Files.list(wave.getParent())) {
                if (files.findAny().isPresent()) throw new AssertionError("Temporary conversion files remain");
            }
            System.out.println("Temporary conversion cleanup passed");
            // Cancel during the first copied input (not a synthetic assertion alone).
            var checks = new java.util.concurrent.atomic.AtomicInteger();
            try {
                FfmpegDecoder.convert(importedSource, game, () -> checks.incrementAndGet() >= 3);
                throw new AssertionError("Cancelled conversion unexpectedly completed");
            } catch (java.io.InterruptedIOException expected) {}
            try (var files = Files.list(wave.getParent())) {
                if (files.findAny().isPresent()) throw new AssertionError("Cancelled conversion left temporary files");
            }
            // A second cancellation after actual process launch exercises the native
            // process cleanup path, whether the short fixture has finished or not.
            var launchChecks = new java.util.concurrent.atomic.AtomicInteger();
            try {
                FfmpegDecoder.convert(importedSource, game, () -> launchChecks.incrementAndGet() >= 6);
                throw new AssertionError("Post-launch cancellation unexpectedly completed");
            } catch (java.io.InterruptedIOException expected) {}
            try (var files = Files.list(wave.getParent())) {
                if (files.findAny().isPresent()) throw new AssertionError("Post-launch cancellation left temporary files");
            }
            // Following conversion must still work; cancellation is per request.
            Path after = FfmpegDecoder.convertPcm(importedSource, game);
            Files.delete(after);
            System.out.println("Cancelled conversion cleanup and subsequent decoder recovery passed");
        } finally {
            try (var files = Files.walk(game)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
    }
    static void writePcmFixture(Path path) throws Exception {
        int frames = 11025, data = frames * 2;
        var b = java.nio.ByteBuffer.allocate(44 + data).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        var ascii = java.nio.charset.StandardCharsets.US_ASCII;
        b.put("RIFF".getBytes(ascii)).putInt(36 + data).put("WAVEfmt ".getBytes(ascii))
                .putInt(16).putShort((short)1).putShort((short)1).putInt(44100).putInt(88200)
                .putShort((short)2).putShort((short)16).put("data".getBytes(ascii)).putInt(data);
        for (int i = 0; i < frames; i++) b.putShort((short)(Math.sin(i * 2 * Math.PI * 440 / 44100) * 4000));
        Files.write(path, b.array(), StandardOpenOption.CREATE_NEW);
    }

    static void writeMp3Fixture(Path media) throws Exception {
        byte[] fixture = Base64.getDecoder().decode(MP3_FIXTURE);
        String hash = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(fixture));
        if (!hash.equals("b0375fda71a79201d4c7f1d8fdc775bf94cecf01c89631e300c3044d94d44c40"))
            throw new AssertionError("Corrupt MP3 test fixture: " + hash);
        Files.write(media, fixture, StandardOpenOption.CREATE_NEW);
    }

    static void writeOggFixture(Path path) throws Exception {
        byte[] fixture = Base64.getDecoder().decode(OGG_FIXTURE);
        String hash = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(fixture));
        if (!hash.equals("ca74f23e3efd8f00549d77970fcab4f0ee1c09c8c38d88b69b6d90bf1d3abb78"))
            throw new AssertionError("Corrupt OGG test fixture");
        Files.write(path, fixture, StandardOpenOption.CREATE_NEW);
    }

    static void verifyPcm(Path wave, double expected) throws Exception {
        try (var in = new java.io.BufferedInputStream(Files.newInputStream(wave));
             var pcm = javax.sound.sampled.AudioSystem.getAudioInputStream(in)) {
            var format = pcm.getFormat();
            double duration = pcm.getFrameLength() / (double) pcm.getFormat().getFrameRate();
            byte[] sample = pcm.readNBytes(4096);
            if (!javax.sound.sampled.AudioFormat.Encoding.PCM_SIGNED.equals(format.getEncoding())
                    || format.getChannels() != 2 || format.getSampleSizeInBits() != 16
                    || format.isBigEndian() || format.getSampleRate() != 44100 || sample.length != 4096
                    || !Double.isFinite(duration) || Math.abs(duration - expected) > 0.20)
                throw new AssertionError("Invalid PCM format or duration");
            boolean nonzero = false;
            for (byte value : sample) if (value != 0) { nonzero = true; break; }
            if (!nonzero) throw new AssertionError("Unexpected silent PCM");
            System.out.println("Validated PCM duration " + duration + "s");
        }
    }

    private static void verify(LocalTrackLibrary.Source source, Path game) throws Exception {
        Path converted = FfmpegDecoder.convert(source, game);
        try {
            if (!converted.getFileName().toString().endsWith(".wav"))
                throw new AssertionError("Decoder must produce PCM WAV");
            verifyPcm(converted, source.extension().equals("mp3") ? 0.25 : 1.5);
        } finally { Files.deleteIfExists(converted); }
    }
}
