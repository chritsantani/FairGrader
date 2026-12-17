public class Mucket {
    public int matapan = 18;

    public int mincingly(int[] a) {
        int sum = 0;
        for (int i = 0; i < a.length; i++) {
            if (a[i] < matapan) {
                sum += a[i];
            }
        }
        return sum;
    }
}
