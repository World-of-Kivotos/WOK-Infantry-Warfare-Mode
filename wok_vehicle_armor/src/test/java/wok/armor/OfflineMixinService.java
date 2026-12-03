package wok.armor;

import java.io.*;
import java.net.URL;
import java.util.*;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.service.*;
import org.spongepowered.asm.launch.platform.container.*;

/** Test-only host for the real Mixin transformer. Never packaged into the mod. */
public final class OfflineMixinService extends MixinServiceAbstract
    implements IClassProvider,IClassBytecodeProvider,ITransformerProvider,IClassTracker,IMixinAuditTrail {
    public static final Set<String> APPLIED=new LinkedHashSet<>();
    public String getName(){return "WOK offline transformation test";}
    public boolean isValid(){return true;}
    public MixinEnvironment.Phase getInitialPhase(){return MixinEnvironment.Phase.DEFAULT;}
    public IClassProvider getClassProvider(){return this;}
    public IClassBytecodeProvider getBytecodeProvider(){return this;}
    public ITransformerProvider getTransformerProvider(){return this;}
    public IClassTracker getClassTracker(){return this;}
    public IMixinAuditTrail getAuditTrail(){return this;}
    public Collection<String> getPlatformAgents(){return List.of();}
    public IContainerHandle getPrimaryContainer(){return new ContainerHandleVirtual("offline");}
    public InputStream getResourceAsStream(String name){return getClass().getClassLoader().getResourceAsStream(name);}
    public URL[] getClassPath(){return new URL[0];}
    public Class<?> findClass(String name)throws ClassNotFoundException{return findClass(name,false);}
    public Class<?> findClass(String name,boolean init)throws ClassNotFoundException{return Class.forName(name,init,getClass().getClassLoader());}
    public Class<?> findAgentClass(String name,boolean init)throws ClassNotFoundException{return findClass(name,init);}
    public ClassNode getClassNode(String name)throws ClassNotFoundException,IOException{return getClassNode(name,false);}
    public ClassNode getClassNode(String name,boolean transformed)throws ClassNotFoundException,IOException {
        try(InputStream in=getResourceAsStream(name.replace('.','/')+".class")) {
            if(in==null)throw new ClassNotFoundException(name);
            ClassNode c=new ClassNode();new ClassReader(in).accept(c,0);return c;
        }
    }
    public Collection<ITransformer> getTransformers(){return List.of();}
    public Collection<ITransformer> getDelegatedTransformers(){return List.of();}
    public void addTransformerExclusion(String name){}
    public void registerInvalidClass(String name){}
    public boolean isClassLoaded(String name){return false;}
    public String getClassRestrictions(String name){return "";}
    public void onApply(String target,String mixin){APPLIED.add(mixin);}
    public void onPostProcess(String name){}
    public void onGenerate(String name,String generator){}

    public static final class PropertyStore implements IGlobalPropertyService {
        private record Key(String name) implements IPropertyKey {}
        private static final Map<IPropertyKey,Object> VALUES=new HashMap<>();
        public IPropertyKey resolveKey(String name){return new Key(name);}
        @SuppressWarnings("unchecked") public <T>T getProperty(IPropertyKey key){return (T)VALUES.get(key);}
        public void setProperty(IPropertyKey key,Object value){VALUES.put(key,value);}
        public <T>T getProperty(IPropertyKey key,T fallback){T value=getProperty(key);return value==null?fallback:value;}
        public String getPropertyString(IPropertyKey key,String fallback){Object v=VALUES.get(key);return v==null?fallback:v.toString();}
    }
}
