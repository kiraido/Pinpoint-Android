package cn.local.pinpoint;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads exactly one pair, without extracting unrelated numbers from prose. */
final class PairReader {
    private static final String LABEL = "经度|纬度|东经|西经|北纬|南纬|LONGITUDE|LATITUDE|LON|LNG|LAT|[NSEW]";
    private static final String NUMBER = "(?:[0-9]{1,18}(?:\\.[0-9]{1,18})?|\\.[0-9]{1,18})";
    private static final Pattern PART = Pattern.compile(
            "(?:("+LABEL+")\\s*[:=]?\\s*)?([+-]?)("+NUMBER+")" +
            "(?:\\s*°(?:\\s*("+NUMBER+")\\s*'(?:\\s*("+NUMBER+")\\s*\")?)?)?" +
            "(?:\\s*("+LABEL+"))?");
    private static final Pattern GAP = Pattern.compile("\\s+|(?=经度|纬度|东经|西经|北纬|南纬)");
    private static final String INVALID = "请输入一组经纬度，例如 111.84,26.58。请核对方向、范围和分秒格式";
    private static final BigDecimal SIXTY = BigDecimal.valueOf(60);

    final String x,y;
    final boolean reversed, ambiguous;
    private PairReader(Part a, Part b, boolean reverse, boolean ambiguous) {
        x = (reverse ? b : a).number;
        y = (reverse ? a : b).number;
        this.reversed = reverse;
        this.ambiguous = ambiguous;
    }
    String display() { return "经度 " + x + "   纬度 " + y; }

    private static final class Part {
        final int axis; // 0 unknown, 1 longitude, 2 latitude
        final String number;
        final boolean fitsLatitude;
        Part(int axis, BigDecimal value) {
            this.axis = axis;
            number = value.stripTrailingZeros().toPlainString();
            fitsLatitude = value.abs().compareTo(BigDecimal.valueOf(90)) <= 0;
        }
    }

    private static int axis(String label) {
        if (label==null) return 0;
        switch (label) {
            case "经度": case "东经": case "西经": case "E": case "W":
            case "LONGITUDE": case "LON": case "LNG": return 1;
            default: return 2;
        }
    }
    private static int direction(String label) {
        if (label==null) return 0;
        switch (label) {
            case "东经": case "北纬": case "E": case "N": return 1;
            case "西经": case "南纬": case "W": case "S": return -1;
            default: return 0;
        }
    }
    private static Part part(String s) {
        Matcher m = PART.matcher(s.trim());
        if (!m.matches()) return null;
        String prefix=m.group(1), suffix=m.group(6), sign=m.group(2);
        if (prefix!=null && suffix!=null &&
                (axis(prefix)!=axis(suffix) || direction(prefix)!=0 || direction(suffix)==0)) return null;
        int direction = direction(suffix!=null ? suffix : prefix);
        if (direction>0 && "-".equals(sign) || direction<0 && "+".equals(sign)) return null;
        BigDecimal degrees = new BigDecimal(m.group(3));
        if (m.group(4)!=null) {
            if (m.group(3).contains(".") || m.group(5)!=null && m.group(4).contains(".")) return null;
            BigDecimal minutes = new BigDecimal(m.group(4));
            BigDecimal seconds = m.group(5)==null ? BigDecimal.ZERO : new BigDecimal(m.group(5));
            if (minutes.compareTo(SIXTY)>=0 || seconds.compareTo(SIXTY)>=0) return null;
            BigDecimal fraction = minutes.multiply(SIXTY).add(seconds);
            if (fraction.signum()!=0 && (degrees.compareTo(BigDecimal.valueOf(180))==0 ||
                    degrees.compareTo(BigDecimal.valueOf(90))==0 && axis(prefix!=null?prefix:suffix)==2)) return null;
            degrees = degrees.add(fraction.divide(BigDecimal.valueOf(3600),18,RoundingMode.HALF_UP));
        }
        if (degrees.compareTo(BigDecimal.valueOf(180))>0) return null;
        if ("-".equals(sign) || direction<0) degrees=degrees.negate();
        return new Part(axis(prefix!=null ? prefix : suffix), degrees);
    }

    private static PairReader candidate(String left, String right) {
        Part a=part(left), b=part(right);
        if (a==null || b==null) return null;
        boolean normal=a.axis!=2 && b.axis!=1 && b.fitsLatitude;
        boolean reverse=a.axis!=1 && b.axis!=2 && a.fitsLatitude;
        if (!normal && !reverse) return null;
        return new PairReader(a,b,!normal,normal && reverse && !a.number.equals(b.number));
    }

    static PairReader read(String raw) {
        if (raw==null || raw.length()>512) throw new IllegalArgumentException("请仅粘贴一组坐标（最多 512 个字符）");
        String s=raw.toUpperCase(Locale.ROOT).replace('，',',').replace('、',',').replace('；',';')
                .replace('：',':').replace('。','.').replace('．','.').replace('−','-').replace('－','-')
                .replace('＋','+').replace('º','°').replace('′','\'').replace('’','\'')
                .replace('″','"').replace('”','"').replace("''","\"").replace('分','\'').replace('秒','"')
                .replace('\u00a0',' ').replace('\u3000',' ').trim();
        for (int i=0;i<10;i++) s=s.replace((char)('０'+i),(char)('0'+i));
        s=s.replaceAll("(?<=[0-9])\\s*度","°");
        String[] split=s.split("[,;]",-1);
        PairReader result=null;
        if (split.length==2) result=candidate(split[0],split[1]);
        else if (split.length==1) {
            Matcher gaps=GAP.matcher(s);
            while (gaps.find()) {
                if (gaps.start()==0) continue;
                PairReader next=candidate(s.substring(0,gaps.start()),s.substring(gaps.end()));
                if (next==null) continue;
                if (result!=null && (!next.x.equals(result.x) || !next.y.equals(result.y)))
                    throw new IllegalArgumentException("方向标记位置不明确，请用逗号分开两项");
                result=next;
            }
        }
        if (result==null) throw new IllegalArgumentException(INVALID);
        return result;
    }
}
