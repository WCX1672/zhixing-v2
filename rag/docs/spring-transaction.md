# Spring 事务原理与失效场景

## 声明式事务是怎么生效的

@Transactional 依赖 Spring AOP 生成代理对象：容器启动时对标注了注解的 Bean 创建代理，
调用进入代理后由 TransactionInterceptor 开启事务、执行业务方法、再提交或回滚。
因此只有「经过代理」的调用才有事务，这也是自调用失效的根本原因。

## 常见失效场景

同类内部方法直接调用（this.method()）不走代理，事务不生效；
方法不是 public，或被 final 修饰，代理无法覆写；
异常被 catch 后没有重新抛出，事务拦截器感知不到失败；
抛出受检异常默认不回滚，需要显式写 rollbackFor = Exception.class；
多数据源或异步线程中，事务上下文不会自动传播。

## 传播行为怎么选

REQUIRED 是默认值，有事务就加入、没有就新建，适合绝大多数业务；
REQUIRES_NEW 会挂起外层事务另开一个，适合「日志/审计必须落库」的场景；
NESTED 依赖保存点，外层回滚会连带内层；
SUPPORTS 与 NOT_SUPPORTED 多用于只读查询。

## 事务与锁的关系

事务隔离级别决定可见性，行锁决定并发写入。InnoDB 默认 REPEATABLE READ，
通过 MVCC 实现快照读，当前读（select ... for update）会加临键锁。
长事务会持有锁并撑大 undo log，应在事务内避免远程调用与大文件处理。