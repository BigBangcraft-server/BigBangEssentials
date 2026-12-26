import com.pedrodalben.bigbangessentials.economy.gems.pix.Probe;
import java.nio.file.Path;

class PortalTest {
    public static void main(String[] args) throws Exception {
        try(var probe=new Probe(); var portal=new GemPortal(Path.of(args[0]),
                System.getenv("PIX_LAB_STORE_PASSWORD").toCharArray(),0,0,probe.port())){
            System.out.println(portal.historyPort()+" "+portal.notificationPort());
            System.in.read();
        }
    }
}
