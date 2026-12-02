package com.varun.taskmgmtapi.ServiceImpl;

import com.varun.taskmgmtapi.dto.TaskDto.CreateTaskRequest;
import com.varun.taskmgmtapi.dto.TaskDto.TaskResponse;
import com.varun.taskmgmtapi.dto.TaskDto.UpdateTaskRequest;
import com.varun.taskmgmtapi.dto.TaskDto.UpdateTaskStatusRequest;
import com.varun.taskmgmtapi.events.TaskCacheEvictionEvent;
import com.varun.taskmgmtapi.exception.InvalidRoleException;
import com.varun.taskmgmtapi.exception.ResourceNotFoundException;
import com.varun.taskmgmtapi.exception.UserNotFoundException;
import com.varun.taskmgmtapi.models.Role;
import com.varun.taskmgmtapi.models.Task;
import com.varun.taskmgmtapi.models.TaskStatus;
import com.varun.taskmgmtapi.models.User;
import com.varun.taskmgmtapi.repository.TaskRepo;
import com.varun.taskmgmtapi.repository.UserRepo;
import com.varun.taskmgmtapi.service.TaskCacheService;
import com.varun.taskmgmtapi.service.TaskService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
//@Service simply tell Spring to call the class's constructor
public class TaskServiceImpl implements TaskService {
    private static final Logger logger =
            LoggerFactory.getLogger(TaskServiceImpl.class);
    private final TaskRepo  taskRepo;
    private final UserRepo userRepo;
    private final TaskCacheService taskCacheService;
    private final ApplicationEventPublisher eventPublisher;

    public TaskServiceImpl(TaskRepo taskRepo, UserRepo userRepo, TaskCacheService taskCacheService, ApplicationEventPublisher eventPublisher) {
        this.taskRepo = taskRepo;
        this.userRepo=userRepo;
        this.taskCacheService = taskCacheService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public TaskResponse createTask(CreateTaskRequest createTaskRequest,Long currentUserId, boolean isAdmin) {
        /*
        suppose the business requirement says task titles must be unique
        if(taskRepo.existsByTitle(createTaskRequest.getTaskName())){
        throw new ResourceAlreadyExistsException("task already exists with name : "+createTaskRequest.getTaskName());
        }
         */
        Task task=new Task();
        task.setTitle(createTaskRequest.getTaskName());
        task.setDescription(createTaskRequest.getTaskDescription());
        task.setDueDate(createTaskRequest.getDueDate());
        if(!isAdmin) {
            //NORMAL USER: task should be auto-assigned to the user itself,check if this user exists in db or not
            User currentUser=userRepo.findById(currentUserId)
                    .orElseThrow(()->new UserNotFoundException("User with id " +currentUserId+" not found"));
            task.setAssignedUser(currentUser);
        }
        else{
            //if logged in User is ADMIN: if current User is Admin, then he can assign the task to anyone
            Long assignedUserId= createTaskRequest.getAssignedUserId();

            if(assignedUserId==null){
                //admin has no one to assign this task, so assign the task to this Admin itself
                //first check if admin exits in our db or not
                User user=userRepo.findById(currentUserId)
                                .orElseThrow(()->new UserNotFoundException("User with id " +currentUserId+" not found"));
                task.setAssignedUser(user);
            }
            else{
                //check if assignedUser exists in DB or not. if exists assign the task to the User
                User assignedUser=userRepo.findById(assignedUserId)
                        .orElseThrow(()->new UserNotFoundException("User with id " +assignedUserId+" not found"));

                task.setAssignedUser(assignedUser);
            }
        }
        taskRepo.save(task);
        logger.info("Task created successfully. Task ID: {}", task.getId());
        return convertToResponse(task);
    }

    /*
    in case of caching: It is not  recommended  to simply add @Cacheable above this method:
    because, on a cache hit, Spring can skip the method entirely, including the ownership check.
    we have to make a change so that:
    1. ownership is checked on every requst
    2.The task response is retrieved from Redis when available.
    3.MySQL is queried for the response only on a cache miss.

    hence in TaskRepo, we have to add this mehtod:boolean existsByIdAndAssignedUser_Id(Long taskId, Long userId);
    This lets us check whether the task belongs to the logged-in user without retrieving the complete task object.
    e.g taskId=5 and userId=10 will return true and taskId=5 and userId=20 will return false
    An ADMIN won't need this ownership restriction.
    We'll create a separate class rather than putting @Cacheable in TaskServiceImpl.because Spring's caching uses proxies. Calling a cacheable method from another method in the same class can bypass the caching mechanism.
     */
    @Override
    @Transactional(readOnly = true)
    public TaskResponse getTasksById(Long taskId, Long currentUserId, boolean isAdmin) {

        if (!isAdmin) {
            boolean isOwner = taskRepo.existsByIdAndAssignedUser_Id(taskId, currentUserId);
            if (!isOwner) {
                if (!taskRepo.existsById(taskId)) {
                    throw new ResourceNotFoundException(
                            "Task with id " + taskId + " not found");
                }
                throw new AccessDeniedException(
                        "You are not authorised to perform this action");
            }
        }

        else {
            if (!taskRepo.existsById(taskId)) {
                throw new ResourceNotFoundException(
                        "Task with id " + taskId + " not found");
            }
        }
//        System.out.println("TaskCacheService bean class: "
//                + taskCacheService.getClass().getName());
//
//        System.out.println("Calling RedisTaskCacheServiceImpl...");
        logger.debug("TaskCacheService bean class: {}",
                taskCacheService.getClass().getName());

        logger.debug("Fetching task response from cache service. Task ID: {}", taskId);
        return taskCacheService.getTaskResponse(taskId);

        /*
Authorization versus caching
Your current getTasksById() checks ownership in MySQL before calling Redis.

That means:
1. USER requests a task.
2. MySQL verifies ownership.
3. Redis returns the cached response, if available.
Although this adds a database query, it is intentional security protection. We should not remove this ownership check just to improve cache performance.

Otherwise, a user could potentially access another user's cached task.
        Why are we checking existsById() separately?
Consider these scenarios:
Scenario	Expected result
USER requests own task	Allowed
USER requests another user's task	403 Forbidden
USER requests nonexistent task	404 Not Found
ADMIN requests any existing task	Allowed
ADMIN requests nonexistent task	404 Not Found

We preserve these behaviors even though the task response is now cached.
Step 8: Understand the new flow
Every request:

getTasksById()
Check task ownership / existence in MySQL
taskCacheService.getTaskResponse(taskId)
Redis hit
Return cached response
Redis miss
Fetch and cache response
One important distinction: We are caching the task response, not the authorization decision. Authorization is checked on every request.

after this, let's implement the next important part: Cache invalidation.

         */
    }

    //this function is basically converting Task to TaskResponse
    //this method converts a JPA Task entity into a TaskResponse DTO
    private TaskResponse convertToResponse(Task task) {
        //koi bhi Task Obj ko TaskResponse obj me kasie convert kare?
        Long assignedUserId=null;
        String assignedUserName=null;

        if(task.getAssignedUser()!=null) {
            assignedUserId=task.getAssignedUser().getId();
            assignedUserName=task.getAssignedUser().getName();
        }

        return new TaskResponse(
                    task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatus(),
                task.getDueDate(),
                assignedUserId,
                assignedUserName,
                task.getCreatedAt(),
                task.getUpdatedAt()
        );

    }

//    @Override
//    @Transactional(readOnly = true)
//    public TaskResponse getTasksById(Long taskId) {
//        Task task=taskRepo.findById(taskId)
//                .orElseThrow(()-> new ResourceNotFoundException("Task with id: " + taskId + " not found!"));
//        //here  java is saying : "I'm giving you a small piece of code. Don't execute it now.
//        // Execute it only if the Optional is empty."
//        //When you need the exception, create this exception or else if Optional is not empty return Task
//
//
//        return convertToResponse(task);
//    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskResponse> getAllTasks() {
        //By default, Spring Data's JpaRepository.findAll() returns a List<Task>, not an Optional
        List<Task> tasks=taskRepo.findAll();
        List<TaskResponse> taskResponses=new ArrayList<>();
        for(Task task:tasks){
            TaskResponse taskResponse=convertToResponse(task);
            taskResponses.add(taskResponse);
        }
        return taskResponses;
        /*
        Task 1 → convertToResponse() → TaskResponse 1
        Task 2 → convertToResponse() → TaskResponse 2
        Task 3 → convertToResponse() → TaskResponse 3
         */
    }

    @Override
    @Transactional
    public TaskResponse UpdateTask(Long taskId, UpdateTaskRequest updateTaskRequest, Long currentUserId, boolean isAdmin) {

        Task task=taskRepo.findById(taskId)
                .orElseThrow(()-> new ResourceNotFoundException("Task with id: " + taskId + " not found!"));

        //Check whether the current user owns this task.
        //Apply the ownership rule
        boolean isOwner=task.getAssignedUser()!=null && task.getAssignedUser().getId().equals(currentUserId);

        //    // Deny access if the user is neither ADMIN nor the owner.
        if(!isOwner && !isAdmin) {
            throw new AccessDeniedException("You are not allowed to perform this action!");
        }

        task.setTitle(updateTaskRequest.getTaskName());
        task.setDescription(updateTaskRequest.getDescription());
        task.setDueDate(updateTaskRequest.getDueDate());
        //task.setStatus(updateTaskRequest.getStatus());

        taskRepo.save(task);
        logger.info("Task updated successfully. Task ID: {}", taskId);

        // Remove old cached response
        //taskCacheService.evictTaskCache(taskId);
        eventPublisher.publishEvent(new TaskCacheEvictionEvent(taskId));
        //The listener will take care of Redis eviction after the transaction commits.
        //this is production-level Spring concept: transaction synchronization through application events.

        //complete flow- Transaction-aware cache eviction changes
//1. taskServiceImpl(updates or deletes task in Mysql and publishes the event)
        //2.TaskCacheEvictionEvent(carries taskId and waits for successfull commit)
        //3. TaskCacheEvictionListner(handles event after commit)
        //4. RedistaskCacheServiceImpl evicts task from redis
        return convertToResponse(task);
    }


//    @Override
//    @Transactional
//    public TaskResponse UpdateTask(Long taskId,UpdateTaskRequest updateTaskRequest) {
//        //We could technically put the ID inside UpdateTaskRequest
//        //but in REST APIs--> it is cleaner to keep
//        //URL → identifies the resource
//        //Body → contains the changes
//
//        Task task=taskRepo.findById(taskId)
//                .orElseThrow(() ->
//                        new ResourceNotFoundException("Task with id: " + taskId + " not found!"));
//
//        task.setTitle(updateTaskRequest.getTaskName());
//        task.setDescription(updateTaskRequest.getDescription());
//        task.setDueDate(updateTaskRequest.getDueDate());
//        task.setStatus(updateTaskRequest.getStatus());
//
//        Task UpdatedTask=taskRepo.save(task);
//        return convertToResponse(UpdatedTask);
//    }


    @Override
    @Transactional
    public void deleteTask(Long id) {
        Task task=taskRepo.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Task with id: " + id + " not found!"));

        taskRepo.delete(task);
        logger.info("Task deleted successfully. Task ID: {}", id);
        // Remove corresponding entry from Redis
        //taskCacheService.evictTaskCache(id);
        eventPublisher.publishEvent(new TaskCacheEvictionEvent(id));
        //The listener will take care of Redis eviction after the transaction commits.

        /*
        our current eviction calls happen after repository operations, but that does not necessarily mean the database transaction has committed.
        For example, if a transaction later rolls back, the cache could already have been evicted.
        That's not necessarily incorrect, but we should make cache eviction transaction-aware.

        so we will evict the Redis entry only after the MySQL transaction successfully commits.

        why it matters?
        Imagine this sequence:
1. MySQL updates a task.
2. Redis cache is evicted.
3. Something goes wrong before the database transaction commits.
4. MySQL rolls back the update.

so, Now Redis has lost its entry even though the database update failed.it creates unnecessary cache misses
can avoid that by using Spring's beforeInvocation = false (the default) together with transaction-aware eviction after commit.
We'll implement this using Spring's @TransactionalEventListener
         */
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskResponse> getTasksByUserId(Long userId) {

        List<TaskResponse> taskResponses=new ArrayList<>();
        List<Task>tasks=taskRepo.findByAssignedUserId(userId);

        for(Task task : tasks){
            TaskResponse response=convertToResponse(task);
            taskResponses.add(response);
        }
        return taskResponses;

    }

    @Override
    @Transactional
    //@Transactional is the Safety Supervisor standing over the Hibernate.
    // It ensures that either the entire job is finished successfully or nothing happens at all.
    //• With @Transactional: If any error occurs midway,
    // Spring and Hibernate will Rollback (undo) everything.
    // If everything succeeds, it will Commit (permanently save) the changes.

    //assign task to be used as task reassignment endpoint
    //When a task is reassigned to another user, its cached TaskResponse becomes outdated because it contains the assigned user's ID and name.
    public TaskResponse assignTask(Long taskId, Long userId) {
        Task task=taskRepo.findById(taskId)
                .orElseThrow(()->
                        new ResourceNotFoundException("Task with id "+taskId+" not found!"));

        User user= userRepo.findById(userId)
                .orElseThrow(()->
                        new ResourceNotFoundException("User with id "+userId+" not found!"));

        //assign the task to the user
        task.setAssignedUser(user);

        //taskRepo.save(task);
        //no need to write above line because we are inside @Transactional and task is a managed JPA Entity
        //when we do above : task.setAssignedUser(user); Hibernate detects that the entity changed
        //at the time of transaction commit, it performs :"Update Tasks SET assigned_user_id=102 where id=1;
        //This is called dirty checking.
        //u can still keep it, but for a managed entity loaded inside the transaction, it isn't strictly necessary
        taskRepo.save(task);
        eventPublisher.publishEvent(new TaskCacheEvictionEvent(taskId));
        return convertToResponse(task);
        /*
        Hibernate dirty checking is an automatic optimization mechanism that tracks changes made to managed entities and synchronizes them with the database without requiring you to explicitly call update() or save() statements.
The term "dirty" simply refers to any entity whose in-memory state has changed or diverged from its original database state during a transaction

The entire mechanism relies on Hibernate's Persistence Context (the first-level cache) and operates in a clear lifecycle:
1. Snapshot Creation: When you retrieve an entity from the database (e.g., using session.get() or a JPQL query), Hibernate loads it into memory and immediately creates a raw snapshot copy of its original field values.
2. In-Memory Modification: As your application logic updates fields on that Java object (e.g., user.setEmail("new@email.com")), only the live object changes. The background snapshot stays the same.
3. The Flush Process: Before a transaction commits (or when you call session.flush()), Hibernate scans the persistence context.
4. Comparison & SQL Generation: Hibernate iterates through all managed entities, matching the current state of each property against its original snapshot.
If any properties differ, the entity is marked "dirty," and Hibernate automatically constructs and executes the required SQL UPDATE statement.
         */
    }

    @Override
    @Transactional //-it means JPA dirty checking will normally persist chnages to a managed entity when the transaction commits
    public TaskResponse changeTaskStatus(Long taskId, UpdateTaskStatusRequest updateTaskStatusRequest,Long currentUserId, boolean isAdmin) {
        //1. find task
        Task task=taskRepo.findById(taskId)
                .orElseThrow(()->
                        new ResourceNotFoundException("Task with id: "+taskId+" not found!"));

        //2. check ownership
        boolean isOwner=task.getAssignedUser()!=null && task.getAssignedUser().getId().equals(currentUserId);
        if(!isOwner && !isAdmin) {
            throw new AccessDeniedException("You are not authorised to perform this action!");
        }

//        if(task.getStatus().equals(TaskStatus.TODO)) {
//            //allow only change to TaskStatus.IN_PROGRESS
//            if(updateTaskStatusRequest.getStatus().equals(TaskStatus.IN_PROGRESS)){
//                task.setStatus(TaskStatus.IN_PROGRESS);
//            }
//        }
//        else if(task.getStatus().equals(TaskStatus.IN_PROGRESS)) {
//            //allow only change to TaskStatus.TODO and TaskStatus.DONE
//            if(updateTaskStatusRequest.getStatus().equals(TaskStatus.DONE)){
//                task.setStatus(TaskStatus.DONE);
//            }
//            else if(updateTaskStatusRequest.getStatus().equals(TaskStatus.TODO)){
//                task.setStatus(TaskStatus.TODO);
//            }
//        }
//
//        else if (task.getStatus().equals(TaskStatus.DONE)){
//            //allow only change to TaskStatus.IN_PROGRESS
//            if(updateTaskStatusRequest.getStatus().equals(TaskStatus.IN_PROGRESS)){
//                task.setStatus(TaskStatus.IN_PROGRESS);
//            }
//        }
        boolean isValidTransition=false;
        TaskStatus requestedStatus=updateTaskStatusRequest.getStatus();
        //validate status Transition
        if(task.getStatus()==TaskStatus.TODO){
            isValidTransition=requestedStatus==TaskStatus.IN_PROGRESS;
        }
        else if(task.getStatus()==TaskStatus.IN_PROGRESS){
            isValidTransition=(requestedStatus==TaskStatus.DONE|| requestedStatus==TaskStatus.TODO);
        }
        else if(task.getStatus()==TaskStatus.DONE){
            isValidTransition=requestedStatus==TaskStatus.IN_PROGRESS;
        }
        if(!isValidTransition){
            throw new IllegalArgumentException("Invalid Task Status Transition");
        }
        task.setStatus(requestedStatus);
        //updating status should update UpdatedAt Timestamp
        task.setUpdatedAt(LocalDateTime.now());
        //save in mySql
        taskRepo.save(task);
        logger.info("Task status updated successfully. Task ID: {}, New status: {}",
                taskId, requestedStatus);
        //Evict old Redis cache
        //taskCacheService.evictTaskCache(taskId);
        eventPublisher.publishEvent(new TaskCacheEvictionEvent(taskId));
        //our cache gets correctly invalidated when a task's status changes.
        // The next GET fetches the latest data from MySQL and stores it in Redis again.
        //The listener will take care of Redis eviction after the transaction commits.

        return convertToResponse(task);

        /*
        Final business rules
        Your method will now enforce:
        1. Task must exist.
        2. Only the assigned USER or ADMIN can change its status.
        3. TODO → IN_PROGRESS.
        4. IN_PROGRESS → TODO or DONE.
        5. DONE → IN_PROGRESS.
        6. Invalid transitions throw an exception.
        7. Successful updates modify updatedAt and save the task.
         */
    }

    private static  final Set<String> ALLOWED_SORT_FIELDS=
            Set.of(
                    "id",
                    "title",
                    "status",
                    "dueDate",
                    "createdAt",
                    "updatedAt"
            );

    @Override
    @Transactional(readOnly = true)
    //for this method/api, in the task controller itself we have used @PreAuthorize("hasRole('ADMIN')")
    //so only admin can access this endpoint
    public Page<TaskResponse> getAllTheTasksPagewise(int pageNumber, int size, String sortbycolumn, String sortDirection) {

        if(pageNumber<0) {
            throw new IllegalArgumentException("Page number can't be negative");
        }
        if(size<=0 || size>100) {
            throw new IllegalArgumentException("Page Size must be between 1 and 100");
        }

        if(!ALLOWED_SORT_FIELDS.contains(sortbycolumn)) {
            throw new IllegalArgumentException("Invalid Sort field: " + sortbycolumn);
        }
        if(!sortDirection.equals("asc") && !sortDirection.equals("desc")) {
            throw new IllegalArgumentException("Direction must either be asc or desc");
        }


        //Creating the Sorting Configuration object(sorting rules)
        //it creates sorting instructions : e.g. CreatedAt Desc
        Sort sort=Sort.by(Sort.Direction.fromString(sortDirection), sortbycolumn);

        //creating Pagination request
        Pageable pageable = PageRequest.of(pageNumber, size, sort);
        //it tells JPA : "Give me page 0, maximum 5 records, sorted by createdAt descending."
        //Pageable is an interface used by Spring Data JPA to understand database pagination.
        //PageRequest.of(...) packages your page number, page size, and sorting rules into a single setup object.

        Page<Task> tasksPage=taskRepo.findAll(pageable);
        //• This triggers the actual SQL query to your database.
        /*
        • This triggers the actual SQL query to your database.
        • Behind the scenes, Spring Data JPA translates this into a SQL query using LIMIT and OFFSET clauses
        (e.g., SELECT * FROM tasks ORDER BY CreatedAt DESC LIMIT 10 OFFSET 0).

        • It returns a page containing raw database entities (Task).

        Instead of just sending back an array of tasks,
        Spring Boot automatically calculates details like total counts
        so your front-end application knows how to build pagination buttons.

        calculation is like this :
        OFFSET = pageNumber× pageSize
       = 1 × 5
       = 5
         */
        List<TaskResponse> taskResponseList=new ArrayList<>();

        for(Task task:tasksPage.getContent()){
            TaskResponse taskResponse=convertToResponse(task);
            taskResponseList.add(taskResponse);
        }

        return new PageImpl<>(taskResponseList,pageable,tasksPage.getTotalElements());
        //return tasks.map(this::convertToResponse);
        //above is the short form
        /*
        {

        if u make a network request to this endpoint,
        the JSON response looks like this.
        Notice how your actual items are tucked inside content, while everything else is the metadata:
  "content": [
    { "id": 1, "title": "Buy groceries", "status": "PENDING" },
    { "id": 2, "title": "Clean room", "status": "COMPLETED" }
  ],
  "pageable": {
    "pageNumber": 0,
    "pageSize": 2
  },
  "totalPages": 5,
  "totalElements": 10,
  "last": false,
  "size": 2,
  "number": 0,
  "numberOfElements": 2,
  "first": true,
  "empty": false
}
         */

    }

    @Override
    @Transactional(readOnly = true)
    public Page<TaskResponse> getAllTheTasksByUserIdPageWise(Long userId,
                                                             int pageNumber,
                                                             int pageSize,
                                                             String sortBy,
                                                             String direction,
                                                             Long currentUserId,
                                                             boolean isAdmin)
    {

        if (!isAdmin && !userId.equals(currentUserId)) {
            throw new AccessDeniedException(
                    "You are not allowed to view tasks belonging to another user"
            );
        }
        if (pageNumber < 0) {
            throw new IllegalArgumentException("Page number can't be negative");
        }

        if (pageSize <= 0 || pageSize > 100) {
            throw new IllegalArgumentException("Page Size must be between 1 and 100");
        }

        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new IllegalArgumentException("Invalid Sort field: " + sortBy);
        }

        if (!direction.equals("asc") && !direction.equals("desc")) {
            throw new IllegalArgumentException("Direction must either be asc or desc");
        }
        //Why are we doing this?
        //Validation	Prevents
        //pageNumber < 0	Invalid page numbers
        //pageSize <= 0	Empty or invalid page sizes
        //pageSize > 100	Excessively large database requests
        //Allowed sort fields	Invalid sorting columns
        //asc / desc	Invalid sorting directions
        //We are reusing your existing ALLOWED_SORT_FIELDS set, so there is no need to create another one.

        Sort sort=Sort.by(Sort.Direction.fromString(direction), sortBy);

        Pageable pageable=PageRequest.of(pageNumber,pageSize,sort);

        Page<Task> tasksPageforUser=taskRepo.findByAssignedUserId(userId,pageable);

        List<TaskResponse> taskResponseList=new ArrayList<>();

        for(Task task: tasksPageforUser.getContent()){
            taskResponseList.add(convertToResponse(task));
        }

        return new PageImpl<>(taskResponseList,pageable,tasksPageforUser.getTotalElements());
        //this method is saying "Don't give me all tasks. Give me tasks belonging to this particular user, and paginate them.

    }
}
//@Transactional method.
//Hibernate supports dirty checking, which automatically detects changes to managed entities and persists them when the transaction commits.

//I'll check:
//1. Which methods use @Transactional.
//2. Whether database updates are handled atomically.
//3. Whether exceptions trigger the correct rollback behaviour.
//4. Whether any transaction boundaries are missing.